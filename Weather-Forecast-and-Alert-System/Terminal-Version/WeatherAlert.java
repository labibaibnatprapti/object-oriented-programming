import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WeatherAlert {

    static HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    static String download(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();

        HttpResponse<String> response = client.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );

        if (response.statusCode() != 200) {
            throw new Exception("API request failed. HTTP " + response.statusCode());
        }

        return response.body();
    }

    static double getNumber(String json, String key) {
        Matcher matcher = Pattern.compile(
                "\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)"
        ).matcher(json);

        return matcher.find() ? Double.parseDouble(matcher.group(1)) : -999;
    }

    static List<Double> getList(String json, String key) {
        List<Double> values = new ArrayList<>();

        Matcher arrayMatcher = Pattern.compile(
                "\"" + Pattern.quote(key) + "\"\\s*:\\s*\\[([^\\]]*)\\]"
        ).matcher(json);

        if (arrayMatcher.find()) {
            Matcher numberMatcher = Pattern.compile("-?\\d+(?:\\.\\d+)?")
                    .matcher(arrayMatcher.group(1));

            while (numberMatcher.find()) {
                values.add(Double.parseDouble(numberMatcher.group()));
            }
        }

        return values;
    }

    public static String checkAlerts(String city) {
        LinkedHashSet<String> alerts = new LinkedHashSet<>();

        try {
            String encodedCity = URLEncoder.encode(city, StandardCharsets.UTF_8);

            String location = download(
                    "https://geocoding-api.open-meteo.com/v1/search?name="
                            + encodedCity + "&count=1"
            );

            double lat = getNumber(location, "latitude");
            double lon = getNumber(location, "longitude");

            if (lat == -999 || lon == -999) {
                return "City not found.";
            }

            String forecast = download(
                    "https://api.open-meteo.com/v1/forecast"
                            + "?latitude=" + lat
                            + "&longitude=" + lon
                            + "&daily=temperature_2m_max,temperature_2m_min,"
                            + "wind_gusts_10m_max,weather_code"
                            + "&forecast_days=7&timezone=auto"
            );

            List<Double> maxTemps = getList(forecast, "temperature_2m_max");
            List<Double> minTemps = getList(forecast, "temperature_2m_min");
            List<Double> windGusts = getList(forecast, "wind_gusts_10m_max");
            List<Double> weatherCodes = getList(forecast, "weather_code");

            for (int i = 0; i + 2 < maxTemps.size(); i++) {
                if (maxTemps.get(i) >= 40
                        && maxTemps.get(i + 1) >= 40
                        && maxTemps.get(i + 2) >= 40) {
                    alerts.add("HEATWAVE WARNING");
                    break;
                }
            }

            for (double temp : minTemps) {
                if (temp <= 0) {
                    alerts.add("EXTREME COLD WARNING");
                    break;
                }
            }

            int stormDays = Math.min(weatherCodes.size(), windGusts.size());

            for (int i = 0; i < stormDays; i++) {
                if (weatherCodes.get(i) >= 95 || windGusts.get(i) >= 100) {
                    alerts.add("SEVERE STORM WARNING");
                    break;
                }
            }

            String gdacs = download("https://www.gdacs.org/xml/rss.xml")
                    .toLowerCase();

            String cityLower = city.toLowerCase();
            String[] hazards = {"cyclone", "tropical storm", "tsunami"};

            for (String hazard : hazards) {
                if (gdacs.contains(cityLower) && gdacs.contains(hazard)) {
                    alerts.add(hazard.toUpperCase() + " ALERT");
                }
            }

            if (alerts.isEmpty()) {
                return "No extreme weather ahead.";
            }

            return String.join("\n", alerts);

        } catch (Exception e) {
            return "Unable to retrieve extreme weather alerts: " + e.getMessage();
        }
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        System.out.println("=== EXTREME WEATHER ALERT SYSTEM ===");

        while (true) {
            System.out.print("\nEnter city name (or exit): ");

            if (!scanner.hasNextLine()) {
                break;
            }

            String city = scanner.nextLine().trim();

            if (city.equalsIgnoreCase("exit")) {
                break;
            }

            if (city.isEmpty()) {
                System.out.println("Please enter a city name.");
                continue;
            }

            System.out.println("\nChecking alerts for " + city + "...");
            System.out.println(checkAlerts(city));
        }

        scanner.close();
    }
}
