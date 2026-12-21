package org.datasyslab.proj4sedona.defs;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.ProjectionDef;
import org.datasyslab.proj4sedona.transform.Converter;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the spatialreference.org provider stack and Defs remote lookup.
 *
 * <p>The spatialreference.org provider is now a pre-configured
 * {@link UrlCRSProvider} (created via {@link UrlCRSProvider#spatialReference()}),
 * so these tests exercise both the provider and the underlying
 * {@link UrlCRSFetcher} directly for retry / negative-cache behaviour.</p>
 *
 * <p>Some tests require network access to the rolling OSGeo catalog through
 * jsDelivr or raw GitHub and may be slow due to network latency.</p>
 */
class SpatialReferenceFetcherTest {

    /** A UrlCRSFetcher configured exactly like the default spatialReference() provider. */
    private UrlCRSFetcher cdnFetcher;
    private UrlCRSFetcher githubFetcher;

    @BeforeEach
    void setUp() {
        Defs.reset();
        UrlCRSProvider provider = UrlCRSProvider.spatialReference();
        cdnFetcher = provider.getFetcher();
        githubFetcher = provider.getFetchers().get(1);
    }

    @AfterEach
    void tearDown() {
        Defs.reset();
    }

    // ==================== Direct UrlCRSFetcher Tests (OSGeo remote catalog) ====================

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    void testFetchProjJson_EPSG2154() {
        // EPSG:2154 - RGF93 / Lambert-93 (French national projection)
        UrlCRSFetcher.FetchResult result = cdnFetcher.fetch("epsg", "2154");

        assertTrue(result.isSuccess(), "Should fetch PROJJSON for EPSG:2154");
        assertNotNull(result.getBody());
        assertTrue(result.getBody().contains("RGF93") || result.getBody().contains("Lambert"),
                "PROJJSON should contain projection name");
        assertTrue(result.getBody().startsWith("{"), "Should be valid JSON");
        assertEquals(1, result.getAttemptCount(), "Should succeed on first attempt");
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    void testFetchProjJson_NonExistent() throws IOException {
        // A live CDN miss may return a transient HTTP error. Exercise the configured
        // path and negative-cache policy against a deterministic catalog 404.
        HttpServer catalog = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        catalog.createContext("/ref/epsg/999999/projjson.json", exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        catalog.start();
        try {
            UrlCRSFetcher fetcher = UrlCRSFetcher.builder()
                    .baseUrl("http://127.0.0.1:" + catalog.getAddress().getPort())
                    .pathTemplate(cdnFetcher.getPathTemplate())
                    .cacheNotFound(cdnFetcher.isNotFoundCacheEnabled())
                    .notFoundCacheTtl(cdnFetcher.getNotFoundCacheTtl())
                    .build();
            UrlCRSFetcher.FetchResult result = fetcher.fetch("epsg", "999999");
            assertTrue(result.isNotFound(), "Should return NOT_FOUND for non-existent EPSG code");
            assertNull(result.getBody());
            assertTrue(fetcher.isInNotFoundCache("epsg", "999999"),
                    "Rolling CDN misses should be cached for the configured TTL");
            assertEquals(0, fetcher.fetch("epsg", "999999").getAttemptCount());
        } finally {
            catalog.stop(0);
        }
    }

    @Test
    void testNegativeCache() {
        // First call should add to negative cache
        UrlCRSFetcher.FetchResult result1 = githubFetcher.fetch("epsg", "999999");
        assertTrue(result1.isNotFound());

        // Verify it's in the negative cache
        assertTrue(githubFetcher.isInNotFoundCache("epsg", "999999"),
                "GitHub fallback should cache a non-existent code");

        // Second call should return from cache immediately (0 attempts)
        UrlCRSFetcher.FetchResult result2 = githubFetcher.fetch("epsg", "999999");
        assertTrue(result2.isNotFound());
        assertEquals(0, result2.getAttemptCount(), "Should return from cache with 0 attempts");
    }

    @Test
    void testClearNotFoundCache() {
        // Add to negative cache
        githubFetcher.fetch("epsg", "999999");
        assertTrue(githubFetcher.isInNotFoundCache("epsg", "999999"));

        // Clear cache
        githubFetcher.clearNotFoundCache();

        // Should no longer be in cache
        assertFalse(githubFetcher.isInNotFoundCache("epsg", "999999"));
        assertEquals(0, githubFetcher.getNotFoundCacheSize());
    }

    @Test
    void testFetcherDefaults() {
        assertEquals(UrlCRSProvider.SPATIAL_REFERENCE_CDN_BASE_URL,
                cdnFetcher.getBaseUrl());
        assertEquals(UrlCRSProvider.SPATIAL_REFERENCE_GITHUB_BASE_URL,
                githubFetcher.getBaseUrl());
        assertEquals(UrlCRSProvider.SPATIAL_REFERENCE_PATH, cdnFetcher.getPathTemplate());
        assertEquals(UrlCRSProvider.SPATIAL_REFERENCE_CONNECT_TIMEOUT_SECONDS,
                cdnFetcher.getConnectTimeoutSeconds());
        assertEquals(UrlCRSProvider.SPATIAL_REFERENCE_READ_TIMEOUT_SECONDS,
                cdnFetcher.getReadTimeoutSeconds());
        assertEquals(UrlCRSProvider.SPATIAL_REFERENCE_MAX_ATTEMPTS,
                cdnFetcher.getMaxRetries());
        assertEquals(UrlCRSProvider.SPATIAL_REFERENCE_INITIAL_BACKOFF_MS,
                cdnFetcher.getInitialBackoffMs());
        assertEquals(UrlCRSProvider.SPATIAL_REFERENCE_TOTAL_TIMEOUT_SECONDS,
                cdnFetcher.getTotalTimeoutSeconds());
        assertEquals(UrlCRSProvider.SPATIAL_REFERENCE_CIRCUIT_BREAKER_FAILURE_THRESHOLD,
                cdnFetcher.getCircuitBreakerFailureThreshold());
        assertEquals(UrlCRSProvider.SPATIAL_REFERENCE_CIRCUIT_BREAKER_RESET_TIMEOUT,
                cdnFetcher.getCircuitBreakerResetTimeout());
        assertTrue(cdnFetcher.isNotFoundCacheEnabled());
        assertTrue(githubFetcher.isNotFoundCacheEnabled());
        assertEquals(UrlCRSProvider.SPATIAL_REFERENCE_NOT_FOUND_CACHE_TTL,
                cdnFetcher.getNotFoundCacheTtl());
        assertEquals(UrlCRSProvider.SPATIAL_REFERENCE_NOT_FOUND_CACHE_TTL,
                githubFetcher.getNotFoundCacheTtl());
    }

    // ==================== Network Failure Tests ====================

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void testFetchWithUnreachableServer_RetriesAndFails() {
        UrlCRSFetcher fetcher = UrlCRSFetcher.builder()
                .baseUrl("http://localhost:59999")
                .pathTemplate(UrlCRSProvider.SPATIAL_REFERENCE_PATH)
                .connectTimeout(1)
                .readTimeout(1)
                .maxRetries(3)
                .initialBackoffMs(100)
                .build();

        long startTime = System.currentTimeMillis();
        UrlCRSFetcher.FetchResult result = fetcher.fetch("epsg", "4326");
        long elapsed = System.currentTimeMillis() - startTime;

        assertTrue(result.isNetworkError(), "Should return NETWORK_ERROR for unreachable server");
        assertNotNull(result.getLastException(), "Should have a last exception");
        assertEquals(3, result.getAttemptCount(), "Should have attempted 3 times");

        // Verify it took some time (due to retries and backoff)
        assertTrue(elapsed >= 200, "Should have taken time for retries, took " + elapsed + "ms");
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void testFetchRetryCount_VerifyExactlyThreeAttempts() {
        UrlCRSFetcher fetcher = UrlCRSFetcher.builder()
                .baseUrl("http://localhost:59998")
                .pathTemplate(UrlCRSProvider.SPATIAL_REFERENCE_PATH)
                .connectTimeout(1)
                .readTimeout(1)
                .maxRetries(3)
                .initialBackoffMs(50)
                .build();

        UrlCRSFetcher.FetchResult result1 = fetcher.fetch("epsg", "1234");
        assertEquals(3, result1.getAttemptCount(), "First call should make 3 attempts");

        UrlCRSFetcher.FetchResult result2 = fetcher.fetch("epsg", "5678");
        assertEquals(3, result2.getAttemptCount(), "Second call should also make 3 attempts");
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void testFetchWithCustomRetryCount() {
        UrlCRSFetcher fetcher = UrlCRSFetcher.builder()
                .baseUrl("http://localhost:59997")
                .pathTemplate(UrlCRSProvider.SPATIAL_REFERENCE_PATH)
                .connectTimeout(1)
                .readTimeout(1)
                .maxRetries(5)
                .initialBackoffMs(10)
                .build();

        UrlCRSFetcher.FetchResult result = fetcher.fetch("epsg", "4326");

        assertTrue(result.isNetworkError());
        assertEquals(5, result.getAttemptCount(), "Should have attempted 5 times");
    }

    // ==================== Defs Remote Lookup Tests ====================

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    void testDefsGet_RemoteFetch_EPSG2154() {
        // EPSG:2154 is not in the default globals, should be fetched remotely
        ProjectionDef def = Defs.get("EPSG:2154");

        assertNotNull(def, "Should fetch EPSG:2154 from the OSGeo remote catalog");
        assertEquals("EPSG:2154", def.getSrsCode());
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    void testDefsGet_CachesRemoteFetch() {
        // First fetch
        ProjectionDef def1 = Defs.get("EPSG:2154");
        assertNotNull(def1);

        // Second fetch should return cached value (same object)
        ProjectionDef def2 = Defs.get("EPSG:2154");
        assertSame(def1, def2, "Second call should return cached ProjectionDef");
    }

    @Test
    void testDefsGet_LocalRegistryFirst() {
        // Add a custom definition for an EPSG code
        Defs.set("EPSG:99999", "+proj=longlat +datum=WGS84");

        // Should return local definition, not try remote
        ProjectionDef def = Defs.get("EPSG:99999");
        assertNotNull(def);
        assertEquals("longlat", def.getProjName());
    }

    @Test
    void testDefsGet_NoProviders_ReturnsNull() {
        Defs.globals();
        Defs.clearProviders();

        ProjectionDef def = Defs.get("EPSG:2154");
        assertNull(def, "Should return null when no providers are registered");
    }

    @Test
    void testDefsGet_NonAuthorityPattern_ReturnsNull() {
        ProjectionDef def = Defs.get("CUSTOMNAME");
        assertNull(def, "Non-authority pattern should return null");
    }

    @Test
    void testDefsGet_ReturnsNullOnNotFound() {
        ProjectionDef def = Defs.get("EPSG:999999999");
        assertNull(def, "Should return null for non-existent EPSG code");
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void testDefsGet_ThrowsOnNetworkError() {
        // Replace the default spatialReference() provider with one pointing to unreachable server
        Defs.globals();
        Defs.removeProvider("spatialreference.org");
        Defs.registerProvider(
                UrlCRSProvider.builder(UrlCRSProvider.SPATIAL_REFERENCE_NAME)
                        .baseUrl("http://localhost:59995")
                        .pathTemplate(UrlCRSProvider.SPATIAL_REFERENCE_PATH)
                        .connectTimeout(1).readTimeout(1).maxRetries(2).initialBackoffMs(50)
                        .build(),
                101);

        CRSFetchException ex = assertThrows(CRSFetchException.class, () -> {
            Defs.get("ESRI:102001");  // Use ESRI to avoid hitting built-in cache
        });

        assertEquals("ESRI:102001", ex.getCrsCode());
        assertEquals(CRSFetchException.Reason.NETWORK_ERROR, ex.getReason());
        assertTrue(ex.getMessage().contains("Failed to fetch"));
        assertNotNull(ex.getCause(), "Should have underlying cause");
    }

    @Test
    void testCRSFetchException_ContainsAllDetails() {
        Defs.globals();
        Defs.removeProvider("spatialreference.org");
        Defs.registerProvider(
                UrlCRSProvider.builder(UrlCRSProvider.SPATIAL_REFERENCE_NAME)
                        .baseUrl("http://localhost:59993")
                        .pathTemplate(UrlCRSProvider.SPATIAL_REFERENCE_PATH)
                        .connectTimeout(1).readTimeout(1).maxRetries(1).initialBackoffMs(10)
                        .build(),
                101);

        CRSFetchException ex = assertThrows(CRSFetchException.class, () -> {
            Defs.get("ESRI:102001");
        });

        assertNotNull(ex.getCrsCode());
        assertNotNull(ex.getReason());
        assertNotNull(ex.getMessage());

        String str = ex.toString();
        assertTrue(str.contains("ESRI:102001"));
        assertTrue(str.contains("NETWORK_ERROR"));
    }

    // ==================== Integration Tests ====================

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    void testProj4WithRemoteEPSG() {
        Converter conv = Proj4.proj4("EPSG:4326", "EPSG:2154");

        Point paris = new Point(2.35, 48.85);
        Point projected = conv.forward(paris);

        assertTrue(Double.isFinite(projected.x), "Easting should be finite");
        assertTrue(Double.isFinite(projected.y), "Northing should be finite");

        assertTrue(projected.x > 600000 && projected.x < 700000,
                "Easting should be around 650000");
        assertTrue(projected.y > 6800000 && projected.y < 6900000,
                "Northing should be around 6860000");
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    void testRoundTripWithRemoteEPSG() {
        Converter conv = Proj4.proj4("EPSG:4326", "EPSG:2154");

        Point original = new Point(2.35, 48.85);
        Point projected = conv.forward(original);
        Point restored = conv.inverse(projected);

        assertEquals(original.x, restored.x, 1e-6, "Longitude should round-trip");
        assertEquals(original.y, restored.y, 1e-6, "Latitude should round-trip");
    }

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    void testMultipleRemoteEPSGCodes() {
        ProjectionDef def1 = Defs.get("EPSG:32188");
        ProjectionDef def2 = Defs.get("EPSG:28992");

        assertNotNull(def1, "EPSG:32188 should be fetchable");
        assertNotNull(def2, "EPSG:28992 should be fetchable");
    }

    @Test
    void testTransformationThrowsWhenCRSNotFound() {
        assertThrows(IllegalArgumentException.class, () -> {
            Proj4.proj4("EPSG:4326", "ESRI:999999999");
        });
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void testTransformationThrowsOnNetworkError() {
        Defs.globals();
        Defs.removeProvider("spatialreference.org");
        Defs.registerProvider(
                UrlCRSProvider.builder(UrlCRSProvider.SPATIAL_REFERENCE_NAME)
                        .baseUrl("http://localhost:59994")
                        .pathTemplate(UrlCRSProvider.SPATIAL_REFERENCE_PATH)
                        .connectTimeout(1).readTimeout(1).maxRetries(2).initialBackoffMs(50)
                        .build(),
                101);

        CRSFetchException ex = assertThrows(CRSFetchException.class, () -> {
            Proj4.proj4("EPSG:4326", "ESRI:102001");
        });

        assertEquals(CRSFetchException.Reason.NETWORK_ERROR, ex.getReason());
    }

    // ==================== Case Sensitivity Tests ====================

    @Test
    @Timeout(value = 60, unit = TimeUnit.SECONDS)
    void testEpsgPatternCaseInsensitive() {
        ProjectionDef def1 = Defs.get("epsg:2154");
        assertNotNull(def1, "Should handle lowercase 'epsg:'");

        ProjectionDef def2 = Defs.get("EPSG:2154");
        assertSame(def1, def2, "Should return same cached definition regardless of case");
    }
}
