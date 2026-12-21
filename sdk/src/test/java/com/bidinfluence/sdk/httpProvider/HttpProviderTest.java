package com.bidinfluence.sdk.httpProvider;

import com.bidinfluence.sdk.network.BidinfluenceCallback;
import com.bidinfluence.sdk.network.BidinfluenceResponse;
import com.bidinfluence.sdk.utils.SDKLogger;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.SocketPolicy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class HttpProviderTest {

    private MockWebServer server;
    private int previousConnect;
    private int previousRead;

    @Before
    public void setUp() throws Exception {
        SDKLogger.setLoggingEnabled(false);
        previousConnect = HttpProvider.connectTimeoutMs;
        previousRead = HttpProvider.readTimeoutMs;
        HttpProvider.connectTimeoutMs = 400;
        HttpProvider.readTimeoutMs = 400;
        server = new MockWebServer();
        server.start();
    }

    @After
    public void tearDown() throws Exception {
        HttpProvider.connectTimeoutMs = previousConnect;
        HttpProvider.readTimeoutMs = previousRead;
        server.shutdown();
    }

    @Test
    public void http200ParsesAdm() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setBody("{\"adm\":\"<div>banner</div>\",\"position\":2}"));
        Result result = request(server.url("/ad").toString());
        assertNull(result.error);
        assertNotNull(result.response);
        assertEquals(200, result.code);
        assertEquals("<div>banner</div>", result.response.getAdm());
        assertEquals(2, result.response.getPosition());
    }

    @Test
    public void http204IsNoFillNotFailure() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));
        Result result = request(server.url("/ad").toString());
        assertNull(result.error);
        assertNotNull(result.response);
        assertEquals(204, result.code);
        assertEquals("", result.response.getAdm());
    }

    @Test
    public void invalidAdmFailsParse() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200).setBody("%%%not-adm%%%"));
        Result result = request(server.url("/ad").toString());
        assertNull(result.response);
        assertNotNull(result.error);
        assertTrue(result.error.getMessage().contains("Failed to parse"));
    }

    @Test
    public void timeoutIsFailure() throws Exception {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
        Result result = request(server.url("/ad").toString());
        assertNull(result.response);
        assertNotNull(result.error);
    }

    private Result request(String url) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<BidinfluenceResponse> response = new AtomicReference<>();
        AtomicReference<Exception> error = new AtomicReference<>();
        AtomicInteger code = new AtomicInteger(-1);
        HttpProvider.sendGetRequest(url, new BidinfluenceCallback() {
            @Override
            public void onSuccess(int responseCode, BidinfluenceResponse body) {
                code.set(responseCode);
                response.set(body);
                latch.countDown();
            }

            @Override
            public void onFail(Exception e) {
                error.set(e);
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        Result result = new Result();
        result.code = code.get();
        result.response = response.get();
        result.error = error.get();
        return result;
    }

    private static final class Result {
        int code;
        BidinfluenceResponse response;
        Exception error;
    }
}
