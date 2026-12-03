package com.oms.bdd;

import tools.jackson.databind.JsonNode;

/** A captured HTTP response: status, parsed JSON body (may be null), Location and Content-Type headers. */
public record ApiResponse(int status, JsonNode body, String location, String contentType) {
}
