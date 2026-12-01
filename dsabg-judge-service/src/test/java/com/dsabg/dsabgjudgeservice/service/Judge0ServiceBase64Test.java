package com.dsabg.dsabgjudgeservice.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;

class Judge0ServiceBase64Test {

    @Test
    void decodesPlainBase64() {
        String raw = "@@DSABG@@[{\"output\":\"[1,2]\"}]";
        String encoded = Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));

        assertEquals(raw, Judge0Service.decodeBase64Field(encoded));
    }

    @Test
    void decodesBase64WrappedWithNewlines() {
        String raw = "@@DSABG@@[{\"output\":\"[1,2]\"},{\"output\":\"[0,1]\"}]";
        String encoded = Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        // Judge0 returns payloads wrapped at ~60 characters with embedded newlines.
        String wrapped = encoded.replaceAll("(.{60})", "$1\n");

        assertEquals(raw, Judge0Service.decodeBase64Field(wrapped));
    }

    @Test
    void decodesBase64WithCarriageReturnsAndSpaces() {
        String raw = "line one\nline two\n";
        String encoded = Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        String mangled = encoded.substring(0, 4) + " \r\n" + encoded.substring(4) + "\r\n";

        assertEquals(raw, Judge0Service.decodeBase64Field(mangled));
    }

    @Test
    void returnsEmptyForBlankInput() {
        assertEquals("", Judge0Service.decodeBase64Field(null));
        assertEquals("", Judge0Service.decodeBase64Field("   "));
        assertEquals("", Judge0Service.decodeBase64Field("\n\r\n"));
    }

    @Test
    void fallsBackToOriginalTextWhenNotBase64() {
        String notBase64 = "error: something went wrong!";

        assertEquals(notBase64, Judge0Service.decodeBase64Field(notBase64));
    }
}
