package com.bidinfluence.sdk.httpProvider;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.RestrictTo;

import com.bidinfluence.sdk.network.BidinfluenceCallback;
import com.bidinfluence.sdk.privacy.IfaQueryGuard;
import com.bidinfluence.sdk.privacy.PrivacyState;
import com.bidinfluence.sdk.utils.LogRedactor;
import com.bidinfluence.sdk.utils.SDKLogger;
import com.bidinfluence.sdk.network.BidinfluenceResponse;
import com.bidinfluence.sdk.network.BidinfluenceResponseParser;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
public class HttpProvider {

    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();

    /** Package-visible so unit tests can shorten timeouts. */
    static int connectTimeoutMs = 10_000;
    static int readTimeoutMs = 10_000;

    private static volatile Supplier<PrivacyState> privacyStateSupplier;
    private static volatile ResponseObserver responseObserver;

    /** Receives the raw HTTP status and body for the test app. Not used by production rendering. */
    public interface ResponseObserver {
        void onHttpResult(int code, String body);
    }

    public static void setResponseObserver(ResponseObserver observer) {
        responseObserver = observer;
    }

    /**
     * Re-read privacy inside the request executor, before the socket opens.
     * A null supplier leaves the URL unchanged.
     */
    public static void setPrivacyStateSupplier(Supplier<PrivacyState> supplier) {
        privacyStateSupplier = supplier;
    }

    /**
     * Send HTTP request with raw response callback
     */
    public static void sendGetRequest(String urlString, BidinfluenceCallback callback) {
        EXECUTOR.execute(() -> {
            String outboundUrl = prepareOutboundUrl(urlString);
            logFormattedUrl("Sending GET request to:", outboundUrl);
            HttpURLConnection connection = null;
            try {
                URL url = new URL(outboundUrl);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(connectTimeoutMs);
                connection.setReadTimeout(readTimeoutMs);

                int responseCode = connection.getResponseCode();
                SDKLogger.d("HttpProvider", "Response code: " + responseCode);

                if (responseCode == HttpURLConnection.HTTP_NO_CONTENT) {
                    SDKLogger.d("HttpProvider", "HTTP 204 treated as NO_FILL");
                    notifyResponse(responseCode, "");
                    deliver(() -> callback.onSuccess(responseCode, new BidinfluenceResponse("", 0)));
                    return;
                }

                if (responseCode != HttpURLConnection.HTTP_OK) {
                    String errorBody = readStream(connection.getErrorStream());
                    SDKLogger.e("HttpProvider", "HTTP error code: " + responseCode);
                    notifyResponse(responseCode, errorBody);
                    String detail = errorBody == null || errorBody.isEmpty()
                            ? "HTTP error: " + responseCode
                            : "HTTP error: " + responseCode + "\n" + errorBody;
                    deliver(() -> callback.onFail(new Exception(detail)));
                    return;
                }

                String responseBody = readStream(connection.getInputStream());
                notifyResponse(responseCode, responseBody);
                SDKLogger.d("HttpProvider", "Response body length: " + responseBody.length());

                BidinfluenceResponse response = BidinfluenceResponseParser.parse(responseBody);
                if (response != null) {
                    SDKLogger.d("HttpProvider", "Successfully parsed response");
                    deliver(() -> callback.onSuccess(responseCode, response));
                } else {
                    SDKLogger.e("HttpProvider", "Failed to parse response body");
                    deliver(() -> callback.onFail(new Exception("Failed to parse response")));
                }
            } catch (Exception e) {
                SDKLogger.e("HttpProvider", "Request failed: " + e.getMessage(), e);
                notifyResponse(-1, e.getMessage() != null ? e.getMessage() : e.toString());
                deliver(() -> callback.onFail(e));
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private static void notifyResponse(int code, String body) {
        ResponseObserver observer = responseObserver;
        if (observer == null) {
            return;
        }
        String safeBody = body != null ? body : "";
        deliver(() -> {
            try {
                observer.onHttpResult(code, safeBody);
            } catch (RuntimeException ignored) {
            }
        });
    }

    private static String readStream(java.io.InputStream stream) {
        if (stream == null) {
            return "";
        }
        try (java.util.Scanner scanner = new java.util.Scanner(stream).useDelimiter("\\A")) {
            return scanner.hasNext() ? scanner.next() : "";
        }
    }

    private static void deliver(Runnable callback) {
        try {
            Looper main = Looper.getMainLooper();
            if (main != null && Looper.myLooper() != main) {
                new Handler(main).post(callback);
                return;
            }
        } catch (Throwable ignored) {
            // JVM unit tests have no Android main looper.
        }
        callback.run();
    }

    /**
     * Log URL in a formatted, readable way
     */
    /**
     * Called on the transport thread after the request was queued and before the connection opens.
     */
    public static String prepareOutboundUrl(String urlString) {
        Supplier<PrivacyState> supplier = privacyStateSupplier;
        if (supplier == null || urlString == null) {
            return urlString;
        }
        PrivacyState state;
        try {
            state = supplier.get();
        } catch (RuntimeException ignored) {
            state = null;
        }
        return IfaQueryGuard.apply(urlString, state);
    }

    static String formatUrlForLog(String prefix, String urlString) {
        return LogRedactor.formatUrl(prefix, urlString);
    }

    private static void logFormattedUrl(String prefix, String urlString) {
        SDKLogger.v("HttpProvider", formatUrlForLog(prefix, urlString));
    }
}
