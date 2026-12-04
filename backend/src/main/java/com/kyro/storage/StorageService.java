package com.kyro.storage;

import com.kyro.common.ApiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;

/**
 * Supabase Storage (private bucket) via its REST API, using the service-role key which only lives on Render.
 * The browser only ever gets short-lived signed URLs. When SUPABASE_* is not configured, uploads fail with 503.
 */
@Slf4j
@Service
public class StorageService {

    private final String baseUrl;
    private final String serviceKey;
    private final String bucket;
    private final RestClient http;

    public StorageService(@Value("${SUPABASE_URL:}") String baseUrl, @Value("${SUPABASE_SERVICE_ROLE_KEY:}") String serviceKey,
                          @Value("${SUPABASE_STORAGE_BUCKET:kyro-private}") String bucket) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.replaceAll("/+$", "");
        this.serviceKey = serviceKey;
        this.bucket = bucket;
        this.http = RestClient.builder().build();
    }

    public boolean isConfigured() {
        return !baseUrl.isBlank() && serviceKey != null && !serviceKey.isBlank();
    }

    private void requireConfigured() {
        if (!isConfigured()) throw ApiException.unavailable("File storage is not configured on this server.");
    }

    public void upload(String path, byte[] bytes, String contentType) {
        requireConfigured();
        try {
            http.post().uri(baseUrl + "/storage/v1/object/" + bucket + "/" + path)
                    .header("Authorization", "Bearer " + serviceKey).header("x-upsert", "true")
                    .contentType(MediaType.parseMediaType(contentType)).body(bytes).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            log.error("Storage upload failed for {}: {}", path, e.getMessage());
            throw ApiException.unavailable("Could not store the file. Please try again.");
        }
    }

    /** Short-lived signed URL (default 10 minutes). */
    public String signedUrl(String path, int expiresInSeconds) {
        requireConfigured();
        try {
            Map<?, ?> res = http.post().uri(baseUrl + "/storage/v1/object/sign/" + bucket + "/" + path)
                    .header("Authorization", "Bearer " + serviceKey).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expiresIn", expiresInSeconds)).retrieve().body(Map.class);
            Object signed = res == null ? null : res.get("signedURL");
            if (signed == null) throw ApiException.notFound("File");
            return baseUrl + "/storage/v1" + signed;
        } catch (RestClientException e) {
            throw ApiException.unavailable("Could not access the file.");
        }
    }

    public void delete(List<String> paths) {
        if (!isConfigured() || paths.isEmpty()) return;
        try {
            http.method(org.springframework.http.HttpMethod.DELETE).uri(baseUrl + "/storage/v1/object/" + bucket)
                    .header("Authorization", "Bearer " + serviceKey).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("prefixes", paths)).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            log.warn("Storage delete failed for {}: {}", paths, e.getMessage());
        }
    }
}
