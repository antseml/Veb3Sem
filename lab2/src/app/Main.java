package app;

import com.fastcgi.FCGIInterface;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public final class Main {
    private static final List<Result> HISTORY = new ArrayList<Result>();
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final BigDecimal X_LIMIT = BigDecimal.valueOf(3);
    private static final BigDecimal[] ALLOWED_R = {
        BigDecimal.ONE, new BigDecimal("1.5"), BigDecimal.valueOf(2),
        new BigDecimal("2.5"), BigDecimal.valueOf(3)
    };

    private Main() {
    }

    public static void main(String[] args) {
        FCGIInterface fcgi = new FCGIInterface();
        while (fcgi.FCGIaccept() >= 0) {
            handleRequest();
        }
    }

    private static void handleRequest() {
        long startedAt = System.nanoTime();

        try {
            Properties environment = FCGIInterface.request.params;
            String method = environment.getProperty("REQUEST_METHOD", "");
            String query = environment.getProperty("QUERY_STRING", "");

            if (!"GET".equalsIgnoreCase(method.trim())) {
                sendJson(405, "Method Not Allowed",
                        errorJson("Поддерживается только метод GET."));
                return;
            }

            Map<String, List<String>> params = parseQuery(query);
            if (params.containsKey("history")) {
                sendJson(200, "OK", historyJson());
                return;
            }

            String rawX = lastValue(params, "x", "X");
            String rawR = lastValue(params, "r", "R");
            BigDecimal x = requiredNumber(rawX, "X");
            BigDecimal r = requiredNumber(rawR, "R");
            Map<Integer, String> selectedY = readSelectedY(params.get("y"));

            if (x.abs().compareTo(X_LIMIT) > 0) {
                throw new IllegalArgumentException("X должен находиться в диапазоне [-3; 3].");
            }
            if (!isAllowedR(r)) {
                throw new IllegalArgumentException("R должен быть одним из значений 1, 1.5, 2, 2.5, 3.");
            }

            List<Result> results = new ArrayList<>();
            for (Map.Entry<Integer, String> entry : selectedY.entrySet()) {
                boolean hit = AreaChecker.isHit(x, BigDecimal.valueOf(entry.getKey()), r);
                long executionTimeNs = System.nanoTime() - startedAt;
                results.add(new Result(rawX, entry.getValue(), rawR, hit,
                        OffsetDateTime.now().format(TIME_FORMAT), executionTimeNs));
            }

            synchronized (HISTORY) {
                HISTORY.addAll(results);
            }
            sendJson(200, "OK", successJson(results.get(0)));
        } catch (IllegalArgumentException exception) {
            sendJson(400, "Bad Request", errorJson(exception.getMessage()));
        } catch (Exception exception) {
            exception.printStackTrace(System.err);
            sendJson(500, "Internal Server Error",
                    errorJson("Внутренняя ошибка сервера."));
        }
    }

    private static Map<String, List<String>> parseQuery(String query) {
        Map<String, List<String>> params = new HashMap<String, List<String>>();
        if (query == null || query.trim().isEmpty()) {
            return params;
        }

        String[] pairs = query.split("&");
        for (String pair : pairs) {
            if (pair.isEmpty()) {
                continue;
            }
            int separator = pair.indexOf('=');
            String rawKey = separator < 0 ? pair : pair.substring(0, separator);
            String rawValue = separator < 0 ? "" : pair.substring(separator + 1);
            try {
                String key = URLDecoder.decode(rawKey, "UTF-8");
                String value = URLDecoder.decode(rawValue, "UTF-8");
                params.computeIfAbsent(key, ignored -> new ArrayList<>()).add(value);
            } catch (Exception exception) {
                throw new IllegalArgumentException("Некорректная строка запроса.");
            }
        }
        return params;
    }

    private static String lastValue(Map<String, List<String>> params, String key, String name) {
        List<String> values = params.get(key);
        if (values == null) {
            throw new IllegalArgumentException("Параметр " + name + " обязателен.");
        }
        return values.get(values.size() - 1);
    }

    private static BigDecimal requiredNumber(String raw, String name) {
        try {
            BigDecimal value = new BigDecimal(raw.trim().replace(',', '.'));
            if (Math.abs((long) value.scale()) > 8192) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Параметр " + name + " должен быть числом.");
        }
    }

    private static Map<Integer, String> readSelectedY(List<String> values) {
        if (values == null) {
            throw new IllegalArgumentException("Выберите хотя бы одно значение Y.");
        }

        Map<Integer, String> selected = new LinkedHashMap<>();
        for (String raw : values) {
            try {
                int y = requiredNumber(raw, "Y").intValueExact();
                if (y < -3 || y > 5) {
                    throw new ArithmeticException();
                }
                selected.putIfAbsent(y, raw);
            } catch (ArithmeticException exception) {
                throw new IllegalArgumentException("Y должен быть целым числом от -3 до 5.");
            }
        }
        return selected;
    }

    private static boolean isAllowedR(BigDecimal r) {
        for (BigDecimal allowed : ALLOWED_R) {
            if (r.compareTo(allowed) == 0) {
                return true;
            }
        }
        return false;
    }

    private static String successJson(Result current) {
        StringBuilder json = new StringBuilder();
        json.append("{\"status\":\"ok\",\"point\":");
        json.append(current.toJson());
        json.append(",\"history\":[");
        appendHistory(json);
        json.append("]}");
        return json.toString();
    }

    private static String historyJson() {
        StringBuilder json = new StringBuilder();
        json.append("{\"status\":\"ok\",\"history\":[");
        appendHistory(json);
        json.append("]}");
        return json.toString();
    }

    private static void appendHistory(StringBuilder json) {
        synchronized (HISTORY) {
            for (int i = 0; i < HISTORY.size(); i++) {
                if (i > 0) {
                    json.append(',');
                }
                json.append(HISTORY.get(i).toJson());
            }
        }
    }

    private static String errorJson(String message) {
        return "{\"status\":\"error\",\"message\":"
                + jsonString(message)
                + "}";
    }

    private static String jsonString(String value) {
        if (value == null) {
            return "null";
        }
        StringBuilder escaped = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char symbol = value.charAt(i);
            switch (symbol) {
                case '\\':
                    escaped.append("\\\\");
                    break;
                case '"':
                    escaped.append("\\\"");
                    break;
                case '\n':
                    escaped.append("\\n");
                    break;
                case '\r':
                    escaped.append("\\r");
                    break;
                case '\t':
                    escaped.append("\\t");
                    break;
                default:
                    if (symbol < 32) {
                        escaped.append(String.format("\\u%04x", (int) symbol));
                    } else {
                        escaped.append(symbol);
                    }
            }
        }
        return escaped.append('"').toString();
    }

    private static void sendJson(int status, String reason, String body) {
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
        String headers = "HTTP/1.1 " + status + " " + reason + "\r\n"
                + "Content-Type: application/json; charset=UTF-8\r\n"
                + "Content-Length: " + bodyBytes.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "\r\n";

        try {
            OutputStream output = FCGIInterface.request.outStream;
            output.write(headers.getBytes(StandardCharsets.UTF_8));
            output.write(bodyBytes);
            output.flush();
        } catch (IOException exception) {
            throw new RuntimeException("Не удалось отправить ответ.", exception);
        }
    }

    private static final class Result {
        private final String x;
        private final String y;
        private final String r;
        private final boolean hit;
        private final String serverTime;
        private final long executionTimeNs;

        private Result(
                String x,
                String y,
                String r,
                boolean hit,
                String serverTime,
                long executionTimeNs
        ) {
            this.x = x;
            this.y = y;
            this.r = r;
            this.hit = hit;
            this.serverTime = serverTime;
            this.executionTimeNs = executionTimeNs;
        }

        private String toJson() {
            return "{\"x\":" + jsonString(x)
                    + ",\"y\":" + jsonString(y)
                    + ",\"r\":" + jsonString(r)
                    + ",\"hit\":" + hit
                    + ",\"serverTime\":" + jsonString(serverTime)
                    + ",\"executionTimeNs\":" + executionTimeNs
                    + "}";
        }
    }
}
