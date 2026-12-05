import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WeatherAdvisor {

    private static String download(String address) throws IOException {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(address).openConnection();

        try {
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Accept", "application/json");

            int status = connection.getResponseCode();

            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException(
                        "Weather service returned HTTP " + status
                );
            }

            StringBuilder response = new StringBuilder();

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                            connection.getInputStream(), "UTF-8"))) {

                String line;

                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }

            return response.toString();

        } finally {
            connection.disconnect();
        }
    }

    private static double readNumber(String json, String key) {
        String expression =
                "\"" + Pattern.quote(key)
                + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?"
                + "(?:[eE][+-]?\\d+)?)";

        Matcher matcher = Pattern.compile(expression).matcher(json);

        if (!matcher.find()) {
            throw new IllegalArgumentException(
                    "Missing data: " + key
            );
        }

        return Double.parseDouble(matcher.group(1));
    }

    private static double readFirstArrayNumber(String json, String key) {
        String expression =
                "\"" + Pattern.quote(key)
                + "\"\\s*:\\s*\\[\\s*(-?\\d+(?:\\.\\d+)?"
                + "(?:[eE][+-]?\\d+)?)";

        Matcher matcher = Pattern.compile(expression).matcher(json);

        if (!matcher.find()) {
            throw new IllegalArgumentException(
                    "Forecast value is unavailable: " + key
            );
        }

        return Double.parseDouble(matcher.group(1));
    }

    public static void getAdvice(String city) {
        if (city == null || city.trim().isEmpty()) {
            System.out.println("Please enter a city name.");
            return;
        }

        try {
            String encodedCity = URLEncoder.encode(city.trim(), "UTF-8");

            String geoAddress =
                    "https://geocoding-api.open-meteo.com/v1/search"
                    + "?name=" + encodedCity
                    + "&count=1&language=en&format=json";

            String geoJson = download(geoAddress);

            boolean found = Pattern.compile(
                    "\"results\"\\s*:\\s*\\[\\s*\\{"
            ).matcher(geoJson).find();

            if (!found) {
                System.out.println(
                        "City not found. Check its spelling and try again."
                );
                return;
            }

            double latitude = readNumber(geoJson, "latitude");
            double longitude = readNumber(geoJson, "longitude");

            String weatherAddress =
                    "https://api.open-meteo.com/v1/forecast"
                    + "?latitude=" + latitude
                    + "&longitude=" + longitude
                    + "&daily=temperature_2m_max,"
                    + "temperature_2m_min,"
                    + "precipitation_probability_max"
                    + "&temperature_unit=celsius"
                    + "&forecast_days=1"
                    + "&timezone=auto";

            String weatherJson = download(weatherAddress);

            double maxTemp = readFirstArrayNumber(
                    weatherJson, "temperature_2m_max"
            );

            double minTemp = readFirstArrayNumber(
                    weatherJson, "temperature_2m_min"
            );

            double rainProbability = readFirstArrayNumber(
                    weatherJson, "precipitation_probability_max"
            );

            System.out.println("\n===== WEATHER ADVISOR =====");
            System.out.println("City searched: " + city.trim());
            System.out.println("Forecast: Today");
            System.out.printf("Maximum temperature: %.1f C%n", maxTemp);
            System.out.printf("Minimum temperature: %.1f C%n", minTemp);
            System.out.printf(
                    "Maximum rain probability: %.0f%%%n",
                    rainProbability
            );

            System.out.println("\nRecommended Actions:");

            boolean adviceAvailable = false;

            if (maxTemp >= 35) {
                System.out.println("\nHigh Temperature Advice:");
                System.out.println("- Avoid peak afternoon heat.");
                System.out.println("- Wear light, breathable clothes.");
                System.out.println("- Stay hydrated.");
                System.out.println("- Limit prolonged sun exposure.");
                adviceAvailable = true;

            } else if (maxTemp >= 30) {
                System.out.println("\nHot Weather Advice:");
                System.out.println("- Wear light, comfortable clothes.");
                System.out.println("- Stay hydrated.");
                System.out.println("- Take breaks during outdoor activities.");
                adviceAvailable = true;
            }

            if (minTemp <= 12) {
                System.out.println("\nCold Weather Advice:");
                System.out.println("- Wear warm clothes.");
                System.out.println("- Carry a jacket or sweater.");
                System.out.println("- Protect yourself from cold winds.");
                adviceAvailable = true;
            }

            if (rainProbability >= 50) {
                System.out.println("\nRain Advice:");
                System.out.println("- Carry an umbrella or raincoat.");
                System.out.println("- Wear waterproof footwear.");
                System.out.println("- Protect electronic devices from rain.");
                adviceAvailable = true;
            }

            if (!adviceAvailable) {
                System.out.println(
                        "- No advice thresholds were triggered."
                );
            }

            System.out.println(
                    "\nThese suggestions are not official weather alerts."
            );
            System.out.println("==========================");

        } catch (IOException e) {
            System.out.println(
                    "Network/API error: " + e.getMessage()
            );
        } catch (IllegalArgumentException e) {
            System.out.println(
                    "Weather data error: " + e.getMessage()
            );
        }
    }

    public static void main(String[] args) {
        try (Scanner input = new Scanner(System.in)) {
            System.out.print("Enter city name: ");

            if (!input.hasNextLine()) {
                System.out.println("No input received.");
                return;
            }

            getAdvice(input.nextLine());
        }
    }
}
