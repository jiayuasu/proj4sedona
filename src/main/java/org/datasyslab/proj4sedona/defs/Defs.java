package org.datasyslab.proj4sedona.defs;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.core.ProjectionDef;
import org.datasyslab.proj4sedona.parser.CRSSerializer;
import org.datasyslab.proj4sedona.parser.ProjString;
import org.datasyslab.proj4sedona.parser.WktParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.datasyslab.proj4sedona.util.CRSUtils;

/**
 * Global registry of named projection definitions and CRS providers.
 *
 * <p>This class maintains a cache of parsed {@link ProjectionDef} objects and a
 * priority-ordered chain of {@link CRSProvider} instances that are consulted on cache
 * miss. Providers are tried in ascending priority order (lower value = tried first);
 * the first non-null {@link CRSResult} is parsed and cached. A provider exception
 * stops resolution and is propagated rather than being treated as not-found.</p>
 *
 * <p>By default, {@link #globals()} registers two providers:</p>
 * <ul>
 *   <li>{@link BuiltInCRSProvider} at priority <b>100</b> — instant map lookup, no network</li>
 *   <li>{@link UrlCRSProvider#spatialReference()} at priority <b>101</b> — fetches
 *       the OSGeo spatialreference.org catalog through jsDelivr with a raw GitHub fallback</li>
 * </ul>
 *
 * <p>Users can register custom providers at a lower priority to override defaults,
 * or at a higher priority to act as fallback when earlier providers return
 * {@code null}:</p>
 * <pre>
 * Defs.registerProvider(new MyCRSProvider(), 50);  // tried before built-in
 * </pre>
 *
 * <p>Manual overrides via {@link #set(String, String)} and {@link #set(String, ProjectionDef)}
 * go directly into the cache and always take precedence over providers.</p>
 */
public final class Defs {

    /** Cache of parsed projection definitions, keyed by normalized name */
    private static final Map<String, RegisteredDefinition> definitions = new ConcurrentHashMap<>();
    /**
     * Definitions resolved by {@link #getLocal} from non-remote providers, kept apart from
     * {@link #definitions} so an offline lookup never shadows a higher-priority remote
     * provider in ordinary resolution.
     */
    private static final Map<String, ProjectionDef> localDefinitions = new ConcurrentHashMap<>();

    /** Shared Gson instance — thread-safe for read operations. */
    private static final Gson GSON = new Gson();

    /** Flag indicating whether global definitions have been initialized */
    private static volatile boolean globalsInitialized = false;

    /** Pattern to match authority:code (e.g., "EPSG:4326", "ESRI:102001", "IAU_2015:49900") */
    private static final Pattern AUTHORITY_CODE_PATTERN =
        Pattern.compile("^([A-Za-z][A-Za-z0-9_]*):(\\S+)$");

    // ==================== Provider Chain ====================

    // Keep source metadata and execution parameters in the same cache entry across
    // replacement, removal and aliasing. Projection initialization is intentionally lossy.
    private static final class RegisteredDefinition {
        final ProjectionDef projection;
        final String projJson;

        RegisteredDefinition(ProjectionDef projection, String projJson) {
            this.projection = projection;
            this.projJson = projJson;
        }
    }

    /** A provider paired with its priority for ordering. */
    private static final class ProviderEntry implements Comparable<ProviderEntry> {
        final CRSProvider provider;
        final int priority;

        ProviderEntry(CRSProvider provider, int priority) {
            this.provider = provider;
            this.priority = priority;
        }

        @Override
        public int compareTo(ProviderEntry o) {
            return Integer.compare(this.priority, o.priority);
        }
    }

    /** Priority-ordered list of registered providers (thread-safe for reads). */
    private static volatile CopyOnWriteArrayList<ProviderEntry> providers = new CopyOnWriteArrayList<>();

    private Defs() {
        // Utility class - prevent instantiation
    }

    // ==================== Provider Registration ====================

    /**
     * Register a CRS provider at the given priority.
     *
     * <p>Lower priority values are tried first. The default providers use
     * priorities 100 ({@link BuiltInCRSProvider}) and 101
     * ({@link UrlCRSProvider#spatialReference()}), so registering at &lt; 100 will
     * override them.</p>
     *
     * @param provider the provider to register (must have a unique
     *                 {@link CRSProvider#getName() name})
     * @param priority ordering priority (lower = tried first)
     * @throws IllegalArgumentException if a provider with the same name is already registered
     */
    public static synchronized void registerProvider(CRSProvider provider, int priority) {
        if (provider == null) {
            throw new IllegalArgumentException("provider must not be null");
        }
        String name = provider.getName();
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("provider name must not be null or blank");
        }
        for (ProviderEntry e : providers) {
            if (e.provider.getName().equals(name)) {
                throw new IllegalArgumentException(
                    "Provider already registered: " + provider.getName());
            }
        }
        List<ProviderEntry> snapshot = new ArrayList<>(providers);
        snapshot.add(new ProviderEntry(provider, priority));
        Collections.sort(snapshot);
        // Atomic swap: avoids a window where concurrent readers see an empty list
        CopyOnWriteArrayList<ProviderEntry> replacement = new CopyOnWriteArrayList<>(snapshot);
        providers = replacement;
    }

    /**
     * Remove a registered provider by name.
     *
     * @param name the {@link CRSProvider#getName()} of the provider to remove
     * @return {@code true} if a provider was removed
     * @throws IllegalArgumentException if {@code name} is {@code null}
     */
    public static synchronized boolean removeProvider(String name) {
        if (name == null) {
            throw new IllegalArgumentException("Provider name must not be null");
        }
        boolean removed = false;
        List<ProviderEntry> filtered = new ArrayList<>();
        for (ProviderEntry entry : providers) {
            if (entry.provider.getName().equals(name)) {
                removed = true;
            } else {
                filtered.add(entry);
            }
        }
        if (removed) {
            providers = new CopyOnWriteArrayList<>(filtered);
        }
        return removed;
    }

    /**
     * Get an unmodifiable, priority-ordered list of the currently registered providers.
     *
     * @return list of providers (lowest priority first)
     */
    public static List<CRSProvider> getProviders() {
        List<CRSProvider> result = new ArrayList<>();
        for (ProviderEntry e : providers) {
            result.add(e.provider);
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Remove all registered providers.
     *
     * <p><strong>Warning:</strong> primarily intended for testing.</p>
     */
    public static synchronized void clearProviders() {
        providers = new CopyOnWriteArrayList<>();
    }

    // ==================== Definition Cache ====================

    /**
     * Set (register) a projection definition by name.
     *
     * <p>Accepts a PROJ string (starting with "+"), a PROJJSON document (starting
     * with "{"), or a WKT string — mirroring proj4js {@code defs(code, definition)}
     * (incl. proj4js 1a3b130, which fixed PROJJSON registration).</p>
     *
     * @param name The name/code to register the definition under (e.g., "EPSG:4326")
     * @param definition The PROJ string, PROJJSON, or WKT definition
     */
    public static void set(String name, String definition) {
        // Normalize like get()/has()/remove(), so set("epsg:4326", ...) is
        // retrievable via get("EPSG:4326") instead of silently shadowed by providers.
        String key = CRSUtils.normalizeAuthorityCode(name);
        String trimmed = definition == null ? "" : definition.trim();
        if (trimmed.isEmpty()) {
            remove(key);
            return;
        }

        if (trimmed.charAt(0) == '{') {
            definitions.put(key, registerProjJson(key, JsonParser.parseString(trimmed).getAsJsonObject()));
        } else {
            ProjectionDef def = trimmed.charAt(0) == '+'
                    ? ProjString.parse(trimmed) : WktParser.parse(trimmed);
            def.setSrsCode(key);
            definitions.put(key, new RegisteredDefinition(def, null));
        }
        localDefinitions.remove(key);
    }

    /**
     * Set (register) a PROJJSON definition by name.
     * Mirrors proj4js {@code defs(code, projjsonObject)} (proj4js 1a3b130).
     *
     * @param name The name/code to register the definition under
     * @param projjson The PROJJSON document as a parsed Map
     */
    public static void set(String name, Map<String, Object> projjson) {
        String key = CRSUtils.normalizeAuthorityCode(name);
        if (projjson == null) {
            remove(key);
            return;
        }
        definitions.put(key, registerProjJson(key, GSON.toJsonTree(projjson).getAsJsonObject()));
        localDefinitions.remove(key);
    }

    /**
     * Set (register) a projection definition by name.
     *
     * @param name The name/code to register the definition under
     * @param def The ProjectionDef object
     */
    public static void set(String name, ProjectionDef def) {
        String key = CRSUtils.normalizeAuthorityCode(name);
        if (def == null) {
            remove(key);
        } else {
            if (def.getSrsCode() == null) {
                def.setSrsCode(key);
            }
            definitions.put(key, new RegisteredDefinition(def, null));
            localDefinitions.remove(key);
        }
    }

    // ==================== Lookup ====================

    /**
     * Get a projection definition by name.
     *
     * <p>Resolution order:</p>
     * <ol>
     *   <li>Local cache (populated by {@link #set} and previous lookups)</li>
     *   <li>Registered {@link CRSProvider}s in priority order</li>
     * </ol>
     *
     * <p>Authority codes are case-insensitive for the authority part (e.g., "epsg:4326"
     * and "EPSG:4326" are equivalent).</p>
     *
     * @param name The name/code to look up (e.g., "EPSG:4326", "WGS84", "ESRI:102001")
     * @return The ProjectionDef, or null if no provider can resolve the code
     * @throws CRSFetchException if a provider encounters an HTTP or network failure,
     *         open circuit, or invalid response
     */
    public static ProjectionDef get(String name) {
        RegisteredDefinition entry = lookup(name);
        return entry == null ? null : entry.projection;
    }

    /**
     * Get the registered CRS as PROJJSON, or null for an unknown name. Use this
     * for file metadata: a registry document retains its conversion method, datum
     * and axes even when those details are unnecessary for executing a transform.
     * Definitions registered only as projection parameters are serialized on demand.
     */
    public static String getProjJson(String name) {
        RegisteredDefinition entry = lookup(name);
        if (entry == null) {
            return null;
        }
        return entry.projJson != null ? entry.projJson
            : CRSSerializer.toProjJson(new Proj(entry.projection));
    }

    private static RegisteredDefinition lookup(String name) {
        // Auto-initialize globals if not yet done
        if (!globalsInitialized) {
            globals();
        }

        // Normalize authority codes for case-insensitive lookup
        String normalizedName = CRSUtils.normalizeAuthorityCode(name);

        // Check local cache first
        RegisteredDefinition def = definitions.get(normalizedName);
        if (def != null) {
            return def;
        }

        // Try providers if code matches authority:code pattern
        Matcher matcher = AUTHORITY_CODE_PATTERN.matcher(normalizedName);
        if (matcher.matches()) {
            String authority = matcher.group(1).toLowerCase();
            String code = matcher.group(2);
            def = resolveFromProviders(authority, code, normalizedName);
            if (def != null) {
                RegisteredDefinition cached = definitions.putIfAbsent(normalizedName, def);
                return cached != null ? cached : def;
            }
        }

        return null;
    }

    /**
     * Resolve a definition without leaving the local machine.
     *
     * <p>Consults the cache and then every registered provider that does not declare
     * itself {@linkplain CRSProvider#isRemote() remote}, in priority order. Unlike
     * {@link #get(String)}, a miss returns {@code null} instead of falling through to
     * remote catalogs, so callers that must stay offline, such as EPSG identification,
     * can probe candidate codes freely.</p>
     *
     * <p>A hit from a local provider is cached apart from ordinary resolution: a
     * higher-priority remote provider that was skipped here must still win in
     * {@link #get(String)}, so the bundled definition is never written to that cache.
     * The shared cache is read, since it holds the definitions ordinary resolution already
     * settled on.</p>
     *
     * @param name The name/code to look up (e.g., "EPSG:26919")
     * @return The ProjectionDef, or {@code null} if no local source knows the code
     */
    public static ProjectionDef getLocal(String name) {
        if (!globalsInitialized) {
            globals();
        }
        String normalizedName = CRSUtils.normalizeAuthorityCode(name);
        RegisteredDefinition cached = definitions.get(normalizedName);
        if (cached != null) {
            return cached.projection;
        }
        ProjectionDef def = localDefinitions.get(normalizedName);
        if (def != null) {
            return def;
        }
        Matcher matcher = AUTHORITY_CODE_PATTERN.matcher(normalizedName);
        if (!matcher.matches()) {
            return null;
        }
        String authority = matcher.group(1).toLowerCase();
        String code = matcher.group(2);
        for (ProviderEntry entry : providers) {
            if (entry.provider.isRemote()) {
                continue;
            }
            CRSResult result = entry.provider.resolve(authority, code);
            if (result != null) {
                def = parseResult(result, normalizedName).projection;
                if (def != null) {
                    localDefinitions.put(normalizedName, def);
                }
                return def;
            }
        }
        return null;
    }

    /**
     * Get a projection definition by name, throwing if not found.
     *
     * <p>Behaves identically to {@link #get(String)} but throws a
     * {@link CRSFetchException} with {@link CRSFetchException.Reason#NOT_FOUND}
     * instead of returning {@code null}.</p>
     *
     * @param name The name/code to look up (e.g., "EPSG:4326", "WGS84")
     * @return The ProjectionDef (never null)
     * @throws CRSFetchException with {@link CRSFetchException.Reason#NOT_FOUND} if no
     *         provider can resolve the code
     * @throws CRSFetchException if a provider encounters an HTTP or network failure,
     *         open circuit, or invalid response
     */
    public static ProjectionDef getOrThrow(String name) {
        ProjectionDef def = get(name);
        if (def == null) {
            throw new CRSFetchException(name, CRSFetchException.Reason.NOT_FOUND,
                    "CRS definition not found: " + name);
        }
        return def;
    }

    /**
     * Iterate through providers in priority order, parse the first non-null result.
     */
    private static RegisteredDefinition resolveFromProviders(String authority, String code, String fullCode) {
        for (ProviderEntry entry : providers) {
            CRSResult result = entry.provider.resolve(authority, code);
            if (result != null) {
                return parseResult(result, fullCode);
            }
        }
        return null;
    }

    /**
     * Parse a {@link CRSResult} into a {@link ProjectionDef} based on its format.
     */
    private static RegisteredDefinition parseResult(CRSResult result, String fullCode) {
        try {
            ProjectionDef def;
            switch (result.getFormat()) {
                case PROJ4:
                    def = ProjString.parse(result.getDefinition());
                    break;
                case PROJJSON:
                    return registerProjJson(fullCode,
                            JsonParser.parseString(result.getDefinition()).getAsJsonObject());
                case WKT1:
                case WKT2:
                    def = WktParser.parse(result.getDefinition());
                    break;
                default:
                    throw new IllegalArgumentException("Unknown CRSResult format: " + result.getFormat());
            }
            def.setSrsCode(fullCode);
            return new RegisteredDefinition(def, result.getProjJson());
        } catch (CRSFetchException e) {
            throw e; // re-throw provider exceptions as-is
        } catch (Exception e) {
            throw new CRSFetchException(fullCode, CRSFetchException.Reason.INVALID_RESPONSE,
                "Failed to parse CRS definition for " + fullCode + ": " + e.getMessage(), e);
        }
    }

    @SuppressWarnings("unchecked")
    private static RegisteredDefinition registerProjJson(String name, JsonObject json) {
        ProjectionDef def = WktParser.parse((Map<String, Object>) GSON.fromJson(json, Map.class));
        def.setSrsCode(name);
        // Registration supplies the identity even for a custom document without an id.
        // An alias shares this entry and therefore still names the original registered CRS.
        Matcher code = AUTHORITY_CODE_PATTERN.matcher(name);
        if (code.matches()) {
            JsonObject id = new JsonObject();
            id.addProperty("authority", code.group(1));
            try {
                id.addProperty("code", Integer.valueOf(code.group(2)));
            } catch (NumberFormatException e) {
                id.addProperty("code", code.group(2));
            }
            JsonElement declared = json.get("id");
            if (declared == null && json.get("ids") instanceof JsonArray) {
                JsonArray ids = json.getAsJsonArray("ids");
                if (ids.isEmpty() || !sameIdentifier(ids.get(0), id)) {
                    JsonArray registered = new JsonArray();
                    registered.add(id);
                    for (JsonElement existing : ids) {
                        if (!sameIdentifier(existing, id)) {
                            registered.add(existing);
                        }
                    }
                    json.add("ids", registered);
                }
            } else if (!sameIdentifier(declared, id)) {
                json.add("id", id);
            }
        }
        return new RegisteredDefinition(def, GSON.toJson(json));
    }

    private static boolean sameIdentifier(JsonElement declared, JsonObject registered) {
        if (!(declared instanceof JsonObject)) {
            return false;
        }
        JsonObject id = declared.getAsJsonObject();
        return registered.get("authority").equals(id.get("authority"))
                && registered.get("code").equals(id.get("code"));
    }

    // ==================== Cache Inspection ====================

    /**
     * Check if a definition exists in the local cache.
     *
     * <p>Authority codes are case-insensitive for the authority part.</p>
     *
     * @param name The name/code to check
     * @return true if the definition exists in cache
     */
    public static boolean has(String name) {
        if (!globalsInitialized) {
            globals();
        }
        return definitions.containsKey(CRSUtils.normalizeAuthorityCode(name));
    }

    /**
     * Remove a definition from the local cache.
     *
     * <p>Authority codes are case-insensitive for the authority part.</p>
     *
     * @param name The name/code to remove
     * @return The removed definition, or null if it didn't exist
     */
    public static ProjectionDef remove(String name) {
        String key = CRSUtils.normalizeAuthorityCode(name);
        RegisteredDefinition removed = definitions.remove(key);
        ProjectionDef local = localDefinitions.remove(key);
        return removed != null ? removed.projection : local;
    }

    /**
     * Create an alias for an existing cached definition.
     *
     * <p>The alias will point to the same ProjectionDef object as the original.</p>
     * <p>Authority codes are case-insensitive for the authority part.</p>
     *
     * @param alias The new alias name
     * @param existingName The existing definition name
     * @throws IllegalArgumentException if the existing definition doesn't exist
     */
    public static void alias(String alias, String existingName) {
        if (!globalsInitialized) {
            globals();
        }
        String normalizedExisting = CRSUtils.normalizeAuthorityCode(existingName);
        RegisteredDefinition def = definitions.get(normalizedExisting);
        if (def == null) {
            throw new IllegalArgumentException("Definition not found: " + existingName);
        }
        definitions.put(CRSUtils.normalizeAuthorityCode(alias), def);
    }

    // ==================== Initialization ====================

    /**
     * Initialize the registry with default providers.
     *
     * <p>This method is idempotent — calling it multiple times has no effect
     * after the first call. It registers:</p>
     * <ul>
     *   <li>{@link BuiltInCRSProvider} at priority 100</li>
     *   <li>{@link UrlCRSProvider#spatialReference()} at priority 101, backed by
     *       the OSGeo catalog through jsDelivr and raw GitHub</li>
     * </ul>
     *
     * <p>It also pre-populates the cache with common aliases that are not in
     * authority:code format (e.g., {@code WGS84}, {@code GOOGLE}).</p>
     */
    public static synchronized void globals() {
        if (globalsInitialized) {
            return;
        }

        // Register default providers
        BuiltInCRSProvider builtIn = new BuiltInCRSProvider();
        registerProvider(builtIn, 100);
        registerProvider(UrlCRSProvider.spatialReference(), 101);

        // Pre-cache aliases that don't match the authority:code pattern.
        // These names (WGS84, GOOGLE) cannot be resolved by providers because
        // they lack a colon, so we eagerly resolve and cache them here.
        // Resolve directly via provider to avoid re-entering get() → globals().
        CRSResult wgs84Result = builtIn.resolve("epsg", "4326");
        CRSResult webMercResult = builtIn.resolve("epsg", "3857");
        if (wgs84Result != null) {
            RegisteredDefinition wgs84 = parseResult(wgs84Result, "EPSG:4326");
            definitions.put("EPSG:4326", wgs84);
            definitions.put(CRSUtils.normalizeAuthorityCode("WGS84"), wgs84);
        }
        if (webMercResult != null) {
            RegisteredDefinition webMerc = parseResult(webMercResult, "EPSG:3857");
            definitions.put("EPSG:3857", webMerc);
            definitions.put(CRSUtils.normalizeAuthorityCode("EPSG:3785"), webMerc);
            definitions.put(CRSUtils.normalizeAuthorityCode("GOOGLE"), webMerc);
            definitions.put(CRSUtils.normalizeAuthorityCode("EPSG:900913"), webMerc);
            definitions.put(CRSUtils.normalizeAuthorityCode("EPSG:102113"), webMerc);
        }

        // Set flag last so concurrent callers of get() see a fully-initialized state
        globalsInitialized = true;
    }

    /**
     * Get the number of cached definitions.
     *
     * @return The count of definitions in cache
     */
    public static int size() {
        return definitions.size();
    }

    /**
     * Clear all definitions, providers, and reset all flags.
     *
     * <p><strong>Warning:</strong> This is primarily intended for testing.
     * Do not call in production code.</p>
     */
    public static synchronized void reset() {
        definitions.clear();
        localDefinitions.clear();
        providers = new CopyOnWriteArrayList<>();
        globalsInitialized = false;
    }

    /**
     * Check if globals have been initialized.
     *
     * @return true if {@link #globals()} has been called
     */
    public static boolean isGlobalsInitialized() {
        return globalsInitialized;
    }
}
