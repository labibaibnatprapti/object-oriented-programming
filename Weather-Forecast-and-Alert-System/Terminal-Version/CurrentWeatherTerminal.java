import javax.swing.*;
import java.awt.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CurrentWeather {

    public static class WeatherData {
        public String city;
        public String country;
        public String condition;
        public double latitude;
        public double longitude;
        public double temperature;
        public double humidity;
        public double windSpeed;
        public double windDegrees;
        public String windDirection;
        public double pressure;
        public double precipitationProbability;
        public String sunrise;
        public String sunset;
    }

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private static String download(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new Exception("Weather server error (code " + response.statusCode() + ")");
        }
        return response.body();
    }

    private static String section(String json, String name) {
        int start = json.indexOf("\"" + name + "\":{");
        if (start < 0) {
            return "";
        }
        int end = json.indexOf("}", start);
        if (end < 0) {
            return json.substring(start);
        }
        return json.substring(start, end);
    }

    private static String find(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static double number(String text, String key) {
        String value = find(text, "\"" + key + "\":(-?[0-9.]+)");
        return value == null ? 0 : Double.parseDouble(value);
    }

    private static String compass(double degrees) {
        String[] directions = {"N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
                               "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"};
        int index = (int) Math.round(degrees / 22.5) % 16;
        return directions[index];
    }

    private static String describe(int code) {
        switch (code) {
            case 0: return "Clear sky";
            case 1: return "Mainly clear";
            case 2: return "Partly cloudy";
            case 3: return "Overcast";
            case 45:
            case 48: return "Fog";
            case 51:
            case 53:
            case 55: return "Drizzle";
            case 56:
            case 57: return "Freezing drizzle";
            case 61: return "Light rain";
            case 63: return "Moderate rain";
            case 65: return "Heavy rain";
            case 66:
            case 67: return "Freezing rain";
            case 71:
            case 73:
            case 75: return "Snowfall";
            case 77: return "Snow grains";
            case 80:
            case 81:
            case 82: return "Rain showers";
            case 85:
            case 86: return "Snow showers";
            case 95: return "Thunderstorm";
            case 96:
            case 99: return "Thunderstorm with hail";
            default: return "Unknown";
        }
    }

    private static String to12Hour(String time24) {
        if (time24 == null) {
            return "N/A";
        }
        String[] parts = time24.split(":");
        int hour = Integer.parseInt(parts[0]);
        String suffix = hour >= 12 ? "PM" : "AM";
        int hour12 = hour % 12 == 0 ? 12 : hour % 12;
        return hour12 + ":" + parts[1] + " " + suffix;
    }

    public static WeatherData fetch(String city) throws Exception {
        String geoUrl = "https://geocoding-api.open-meteo.com/v1/search?count=1&name="
                + URLEncoder.encode(city, StandardCharsets.UTF_8);
        String geoJson = download(geoUrl);

        int resultsStart = geoJson.indexOf("\"results\":[");
        if (resultsStart < 0) {
            throw new Exception("City not found: " + city);
        }
        String firstResult = geoJson.substring(resultsStart);

        WeatherData data = new WeatherData();
        data.latitude = number(firstResult, "latitude");
        data.longitude = number(firstResult, "longitude");
        data.city = find(firstResult, "\"name\":\"([^\"]*)\"");
        data.country = find(firstResult, "\"country\":\"([^\"]*)\"");
        if (data.city == null) {
            data.city = city;
        }
        if (data.country == null) {
            data.country = "";
        }

        String weatherUrl = "https://api.open-meteo.com/v1/forecast"
                + "?latitude=" + data.latitude
                + "&longitude=" + data.longitude
                + "&current=temperature_2m,relative_humidity_2m,surface_pressure,"
                + "wind_speed_10m,wind_direction_10m,weather_code"
                + "&daily=sunrise,sunset,precipitation_probability_max"
                + "&timezone=auto&forecast_days=1";
        String weatherJson = download(weatherUrl);

        String current = section(weatherJson, "current");
        String daily = section(weatherJson, "daily");
        if (current.isEmpty()) {
            throw new Exception("Weather data is not available for this city.");
        }

        data.temperature = number(current, "temperature_2m");
        data.humidity = number(current, "relative_humidity_2m");
        data.pressure = number(current, "surface_pressure");
        data.windSpeed = number(current, "wind_speed_10m");
        data.windDegrees = number(current, "wind_direction_10m");
        data.windDirection = compass(data.windDegrees);
        data.condition = describe((int) number(current, "weather_code"));

        String rain = find(daily, "\"precipitation_probability_max\":\\[(-?[0-9.]+)");
        data.precipitationProbability = rain == null ? 0 : Double.parseDouble(rain);
        data.sunrise = to12Hour(find(daily, "\"sunrise\":\\[\"[^T\"]*T([0-9:]+)\""));
        data.sunset = to12Hour(find(daily, "\"sunset\":\\[\"[^T\"]*T([0-9:]+)\""));

        return data;
    }

    public static void showWindow(String initialCity) {
        JFrame frame = new JFrame("Current Weather");
        frame.setSize(440, 520);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLocationRelativeTo(null);

        JTextField cityField = new JTextField(initialCity, 15);
        JButton searchBtn = new JButton("Search");
        JPanel top = new JPanel();
        top.add(new JLabel("City:"));
        top.add(cityField);
        top.add(searchBtn);

        String[] names = {"Location", "Condition", "Temperature", "Humidity",
                          "Wind speed", "Wind direction", "Pressure",
                          "Precipitation probability", "Sunrise", "Sunset"};
        JLabel[] values = new JLabel[names.length];
        JPanel grid = new JPanel(new GridLayout(names.length, 2, 8, 8));
        grid.setBorder(BorderFactory.createEmptyBorder(10, 25, 10, 25));
        for (int i = 0; i < names.length; i++) {
            JLabel name = new JLabel(names[i] + ":");
            name.setFont(new Font("Arial", Font.BOLD, 14));
            values[i] = new JLabel("-");
            values[i].setFont(new Font("Arial", Font.PLAIN, 14));
            grid.add(name);
            grid.add(values[i]);
        }

        JLabel status = new JLabel(" ", SwingConstants.CENTER);
        status.setBorder(BorderFactory.createEmptyBorder(5, 5, 10, 5));

        frame.add(top, BorderLayout.NORTH);
        frame.add(grid, BorderLayout.CENTER);
        frame.add(status, BorderLayout.SOUTH);

        Runnable search = () -> {
            String city = cityField.getText().trim();
            if (city.isEmpty()) {
                status.setText("Please enter a city name.");
                return;
            }
            status.setText("Loading...");
            searchBtn.setEnabled(false);

            new SwingWorker<WeatherData, Void>() {
                @Override
                protected WeatherData doInBackground() throws Exception {
                    return fetch(city);
                }

                @Override
                protected void done() {
                    try {
                        WeatherData d = get();
                        String location = d.country.isEmpty() ? d.city : d.city + ", " + d.country;
                        values[0].setText(location);
                        values[1].setText(d.condition);
                        values[2].setText(String.format(Locale.US, "%.1f °C", d.temperature));
                        values[3].setText(String.format(Locale.US, "%.0f %%", d.humidity));
                        values[4].setText(String.format(Locale.US, "%.1f km/h", d.windSpeed));
                        values[5].setText(d.windDirection + " (" + Math.round(d.windDegrees) + "°)");
                        values[6].setText(String.format(Locale.US, "%.0f hPa", d.pressure));
                        values[7].setText(String.format(Locale.US, "%.0f %%", d.precipitationProbability));
                        values[8].setText(d.sunrise);
                        values[9].setText(d.sunset);
                        status.setText(" ");
                    } catch (Exception e) {
                        Throwable cause = e.getCause() != null ? e.getCause() : e;
                        String message = cause.getMessage();
                        if (cause instanceof java.io.IOException) {
                            message = "No internet connection or server unreachable.";
                        }
                        for (JLabel v : values) {
                            v.setText("-");
                        }
                        status.setText(message);
                    } finally {
                        searchBtn.setEnabled(true);
                    }
                }
            }.execute();
        };

        searchBtn.addActionListener(e -> search.run());
        frame.getRootPane().setDefaultButton(searchBtn);
        frame.setVisible(true);
        search.run();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> showWindow("Chittagong"));
    }
}
