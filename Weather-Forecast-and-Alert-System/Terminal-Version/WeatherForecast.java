import  java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WeatherForecast {

    public static class DayForecast {
        public String date, condition;
        public double maxTemp, minTemp, rainChance;
    }

    public static class ForecastResult {
        public String location;
        public List<DayForecast> days = new ArrayList<>();
    }

    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    private static String download(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .build();

        return CLIENT.send(request, HttpResponse.BodyHandlers.ofString()).body();
    }

    private static String first(String text, String key) {
        Matcher m = Pattern.compile("\"" + key + "\":\"?([^\",}\\]]+)").matcher(text);
        return m.find() ? m.group(1) : "";
    }

    private static String[] array(String text, String key) {
        Matcher m = Pattern.compile("\"" + key + "\":\\[([^\\]]+)\\]").matcher(text);
        return m.find() ? m.group(1).replace("\"", "").split(",") : new String[0];
    }

    private static double num(String[] values, int i) {
        try {
            return Double.parseDouble(values[i].trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static String describe(int c) {
        String[] basic = {"Clear sky", "Mainly clear", "Partly cloudy", "Overcast"};

        if (c < 0) return "Unknown";
        if (c <= 3) return basic[c];
        if (c <= 48) return "Fog";
        if (c <= 57) return "Drizzle";
        if (c <= 65) {
            if (c == 61) return "Light rain";
            if (c == 63) return "Moderate rain";
            return "Heavy rain";
        }
        if (c <= 67) return "Freezing rain";
        if (c <= 77) return "Snowfall";
        if (c <= 82) return "Rain showers";
        if (c <= 86) return "Snow showers";
        if (c >= 95) return "Thunderstorm";
        return "Unknown";
    }

    public static ForecastResult fetch(String city) throws Exception {
        String encodedCity = URLEncoder.encode(city, StandardCharsets.UTF_8);

        String geo = download(
                "https://geocoding-api.open-meteo.com/v1/search?count=1&name=" + encodedCity
        );

        if (!geo.contains("\"results\"")) {
            throw new Exception("City not found: " + city);
        }

        ForecastResult result = new ForecastResult();

        String name = first(geo, "name");
        String country = first(geo, "country");

        result.location = (name.isEmpty() ? city : name)
                + (country.isEmpty() ? "" : ", " + country);

        String json = download(
                "https://api.open-meteo.com/v1/forecast?latitude=" + first(geo, "latitude")
                        + "&longitude=" + first(geo, "longitude")
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"
                        + "&timezone=auto&forecast_days=7"
        );

        String[] dates = array(json, "time");
        String[] codes = array(json, "weather_code");
        String[] max = array(json, "temperature_2m_max");
        String[] min = array(json, "temperature_2m_min");
        String[] rain = array(json, "precipitation_probability_max");

        if (dates.length == 0) {
            throw new Exception("Forecast data is not available for this city.");
        }

        for (int i = 0; i < dates.length; i++) {
            DayForecast d = new DayForecast();

            d.date = i == 0
                    ? "Today"
                    : LocalDate.parse(dates[i])
                    .format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH));

            d.condition = describe(i < codes.length ? (int) num(codes, i) : -1);
            d.maxTemp = num(max, i);
            d.minTemp = num(min, i);
            d.rainChance = num(rain, i);

            result.days.add(d);
        }

        return result;
    }

    private static void printForecast(ForecastResult result) {
        System.out.println();
        System.out.println("Weather forecast for: " + result.location);
        System.out.println("--------------------------------------------------------------");
        System.out.printf(Locale.US, "%-12s %-18s %10s %10s %12s%n",
                "Date", "Condition", "Max (C)", "Min (C)", "Rain chance");
        System.out.println("--------------------------------------------------------------");

        for (DayForecast d : result.days) {
            System.out.printf(Locale.US, "%-12s %-18s %10.1f %10.1f %11.0f%%%n",
                    d.date,
                    d.condition,
                    d.maxTemp,
                    d.minTemp,
                    d.rainChance);
        }

        System.out.println("--------------------------------------------------------------");
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        System.out.println("=== Terminal Weather Forecast ===");

        while (true) {
            System.out.print("\nEnter a city name (or type 'exit' to quit): ");
            String city = scanner.nextLine().trim();

            if (city.equalsIgnoreCase("exit")) {
                System.out.println("Goodbye!");
                break;
            }

            if (city.isEmpty()) {
                System.out.println("Please enter a city name.");
                continue;
            }

            System.out.println("Loading forecast...");

            try {
                ForecastResult result = fetch(city);
                printForecast(result);
            } catch (java.io.IOException e) {
                System.out.println("No internet connection or server unreachable.");
            } catch (Exception e) {
                System.out.println("Error: " + e.getMessage());
            }
        }

        scanner.close();
    }
}
