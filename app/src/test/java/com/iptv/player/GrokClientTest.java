package com.iptv.player;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GrokClientTest {

    @Test public void onlyHttpsApiXAiIsAllowed() {
        assertTrue(GrokClient.isAllowedEndpoint("https://api.x.ai/v1/responses"));
        assertFalse(GrokClient.isAllowedEndpoint("http://api.x.ai/v1/responses"));
        assertFalse(GrokClient.isAllowedEndpoint("https://api.x.ai.evil.com/v1/responses"));
        assertFalse(GrokClient.isAllowedEndpoint("https://evil.example/v1/responses"));
        assertFalse(GrokClient.isAllowedEndpoint(null));
        assertFalse(GrokClient.isAllowedEndpoint("not a url"));
    }
}
