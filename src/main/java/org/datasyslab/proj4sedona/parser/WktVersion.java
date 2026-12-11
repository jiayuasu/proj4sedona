package org.datasyslab.proj4sedona.parser;

import java.util.List;
import java.util.regex.Pattern;

/**
 * WKT version detection utilities.
 * Mirrors: wkt-parser/detectWKTVersion.js
 * 
 * Detects whether a WKT string is WKT1 or WKT2 based on characteristic keywords.
 */
public enum WktVersion {
    
    /**
     * WKT1 - Original OGC Well-Known Text format.
     * Uses keywords like PROJCS, GEOGCS, UNIT, SPHEROID.
     */
    WKT1,
    
    /**
     * WKT2 - ISO 19162:2015 and ISO 19162:2019 formats.
     * Uses keywords like PROJCRS, GEOGCRS, LENGTHUNIT, ANGLEUNIT.
     */
    WKT2;

    /** A WKT node written with parentheses: a keyword, then "(" through to a final ")". */
    private static final Pattern PARENTHESIZED_NODE =
        Pattern.compile("\\s*[A-Za-z][A-Za-z0-9_]*\\s*\\(.*\\)\\s*", Pattern.DOTALL);

    /**
     * WKT2 sub-versions.
     */
    public enum Wkt2Version {
        /** WKT2-2015 (ISO 19162:2015) */
        V2015,
        /** WKT2-2019 (ISO 19162:2019) - has USAGE nodes */
        V2019
    }

    /**
     * Detect whether a WKT string is WKT1 or WKT2.
     * 
     * @param wkt The WKT string to analyze
     * @return The detected WKT version
     */
    public static WktVersion detect(String wkt) {
        if (wkt == null || wkt.isEmpty()) {
            return WKT1; // Default to WKT1
        }

        String normalizedWkt = wkt.toUpperCase();

        // Check for WKT2-specific keywords. GEODCRS (WKT2-2015; also covers
        // BASEGEODCRS by substring) is not in wkt-parser's detection list, but the
        // WKT2_2015_SIMPLIFIED convention drops the typed unit keywords
        // (LENGTHUNIT/ANGLEUNIT become UNIT), so without it a simplified GEODCRS
        // document would fall through to the WKT1 branch via its UNIT node.
        // The alternative keywords PROJECTEDCRS, GEOGRAPHICCRS and GEODETICCRS
        // (wkt-parser 087d1e3 reads them, but detects them through a typed unit
        // keyword only) are listed for the same reason.
        if (normalizedWkt.contains("PROJCRS") ||
            normalizedWkt.contains("GEOGCRS") ||
            normalizedWkt.contains("GEODCRS") ||
            normalizedWkt.contains("PROJECTEDCRS") ||
            normalizedWkt.contains("GEOGRAPHICCRS") ||
            normalizedWkt.contains("GEODETICCRS") ||
            normalizedWkt.contains("BOUNDCRS") ||
            normalizedWkt.contains("VERTCRS") ||
            normalizedWkt.contains("LENGTHUNIT") ||
            normalizedWkt.contains("ANGLEUNIT") ||
            normalizedWkt.contains("SCALEUNIT")) {
            return WKT2;
        }

        // Check for WKT1-specific keywords (not strictly necessary, but explicit)
        if (normalizedWkt.contains("PROJCS") ||
            normalizedWkt.contains("GEOGCS") ||
            normalizedWkt.contains("LOCAL_CS") ||
            normalizedWkt.contains("VERT_CS") ||
            normalizedWkt.contains("UNIT")) {
            return WKT1;
        }

        // Default to WKT1 if no specific indicators are found
        return WKT1;
    }

    /**
     * Detect the WKT2 sub-version from a parsed AST.
     * Mirrors: wkt-parser/buildPROJJSON.js detectWKT2Version()
     * 
     * @param root The parsed WKT root node (List structure)
     * @return The detected WKT2 sub-version
     */
    public static Wkt2Version detectWkt2Version(List<Object> root) {
        if (root == null || root.isEmpty()) {
            return Wkt2Version.V2015;
        }

        // Check for WKT2-2019-specific USAGE node
        for (Object child : root) {
            if (child instanceof List) {
                @SuppressWarnings("unchecked")
                List<Object> childList = (List<Object>) child;
                if (!childList.isEmpty() && "USAGE".equals(childList.get(0))) {
                    return Wkt2Version.V2019;
                }
            }
        }

        // Check for PROJCRS, GEOGCRS, BOUNDCRS (valid in both, default to 2015)
        if (!root.isEmpty()) {
            Object first = root.get(0);
            if ("BOUNDCRS".equals(first) || "PROJCRS".equals(first) || "GEOGCRS".equals(first)) {
                return Wkt2Version.V2015;
            }
        }

        // Default to WKT2-2015
        return Wkt2Version.V2015;
    }

    /**
     * Check if a string looks like WKT: it is not a PROJ string, and it either contains
     * a square bracket or is a single node written with parentheses, the alternative
     * WKT delimiter (wkt-parser 1d9f9b8, proj4js e2a6d3f).
     *
     * <p>proj4js treats any string with a parenthesis as WKT, after it has looked the
     * string up in its definition registry. A whole node is required here, a keyword
     * and an opening parenthesis through to a closing one, so that a name such as
     * {@code "NAD83 (HARN) / Texas Centric"} is not taken for WKT; {@code Proj} looks a
     * string up in the registry first for the names that remain ambiguous, such as
     * {@code "NAD83(HARN)"}.</p>
     *
     * @param str The string to check
     * @return true if the string appears to be WKT format
     */
    public static boolean isWkt(String str) {
        if (str == null || str.isEmpty() || str.startsWith("+")) {
            return false;
        }
        return str.contains("[") || PARENTHESIZED_NODE.matcher(str).matches();
    }
}
