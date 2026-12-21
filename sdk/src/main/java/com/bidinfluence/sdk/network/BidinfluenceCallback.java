package com.bidinfluence.sdk.network;

/**
 * Unified callback interface for Bidinfluence ad requests
 * Supports both raw response body and parsed BidinfluenceResponse
 */
public interface BidinfluenceCallback {
    
    /**
     * Called when the request is successful with raw response
     * @param responseCode HTTP response code
     * @param responseBody Raw response body string
     */


    
    /**
     * Called when the request is successful with parsed response
     * @param responseCode HTTP response code
     * @param response Parsed BidinfluenceResponse object
     */
    default void onSuccess(int responseCode, BidinfluenceResponse response) {


    }
    
    /**
     * Called when the request fails
     * @param e Exception that occurred
     */
    void onFail(Exception e);
}
