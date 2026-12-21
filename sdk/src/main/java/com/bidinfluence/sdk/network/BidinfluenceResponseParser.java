package com.bidinfluence.sdk.network;

import com.bidinfluence.sdk.openrtb.OpenRtbPoddedResponseNormalizer;
import com.bidinfluence.sdk.openrtb.PoddedAdResponse;
import com.bidinfluence.sdk.utils.AdmPayloadUtils;
import com.bidinfluence.sdk.utils.SDKLogger;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Utility class to parse JSON responses into BidinfluenceResponse objects.
 */
public class BidinfluenceResponseParser {

    private static final String TAG = "BidinfluenceResponseParser";

    public static BidinfluenceResponse parse(String jsonString) {
        if (jsonString == null || jsonString.trim().isEmpty()) {
            return null;
        }
        String trimmed = jsonString.trim();
        if (trimmed.startsWith("<")) {
            return new BidinfluenceResponse(trimmed, 0);
        }
        try {
            JSONObject json = new JSONObject(trimmed);
            return parse(json, trimmed);
        } catch (JSONException e) {
            SDKLogger.e(TAG, "Failed to parse JSON response: " + e.getMessage());
            String repaired = AdmPayloadUtils.unwrapJsonAdmEnvelope(trimmed);
            if (repaired != null && repaired.trim().startsWith("<")) {
                return new BidinfluenceResponse(repaired, 0);
            }
            return null;
        }
    }

    public static BidinfluenceResponse parse(JSONObject json) {
        return parse(json, json != null ? json.toString() : null);
    }

    private static BidinfluenceResponse parse(JSONObject json, String rawJson) {
        try {
            String adm = json.optString("adm", "");
            int position = json.optInt("position", 0);

            PoddedAdResponse podded = OpenRtbPoddedResponseNormalizer.normalize(json, adm);
            if (podded != null && podded.isPodded()) {
                SDKLogger.d(TAG, "Parsed OpenRTB podded response slots=" + podded.getMarkups().size());
            }

            return new BidinfluenceResponse(adm, position, rawJson, podded);
        } catch (Exception e) {
            SDKLogger.e(TAG, "Failed to parse JSON object: " + e.getMessage());
            return null;
        }
    }
}
