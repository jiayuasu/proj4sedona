package org.datasyslab.proj4sedona.defs;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.transform.Converter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RegisteredMercatorTest {
    private static final String PSEUDO = "Popular Visualisation Pseudo Mercator";
    // Independently computed by PROJ for (10° E, 40° N) on the WGS84 ellipsoid.
    private static final double EASTING = 1113194.907932736;
    private static final double PSEUDO_NORTHING = 4865942.279503174;
    private static final double ELLIPSOIDAL_NORTHING = 4838471.398061136;

    @BeforeEach
    void setUp() {
        Defs.reset();
        Defs.globals();
        Defs.clearProviders();
    }

    @AfterEach
    void tearDown() {
        Defs.reset();
    }

    @Test
    void registeredPseudoMercatorPreservesWebMercatorCoordinates() {
        String document = projectedCrs(PSEUDO, 1024, ",\"id\":{\"authority\":\"EPSG\",\"code\":3857}");
        Defs.set("EPSG:3857", document);
        Defs.alias("survey-tiles", "EPSG:3857");

        assertCoordinates("EPSG:3857", PSEUDO_NORTHING);
        assertCoordinates("survey-tiles", PSEUDO_NORTHING);

        Defs.set("EPSG:3857", "+proj=longlat +datum=WGS84");
        assertCoordinates(document, PSEUDO_NORTHING);
        assertCoordinates("survey-tiles", PSEUDO_NORTHING);
    }

    @Test
    void sphericalMercatorRetainsItsOwnConversionParameters() {
        String document = projectedCrs("Mercator (1SP) (Spherical)", 9841,
                ",\"id\":{\"authority\":\"EPSG\",\"code\":3785}")
                .replace("\"semi_major_axis\":6378137,\"inverse_flattening\":298.257223563",
                        "\"radius\":6378137");
        Proj spherical = new Proj(document);
        assertEquals("EPSG:3785", spherical.toEpsgCode());
        assertCoordinates(document, PSEUDO_NORTHING);
        assertCoordinates(spherical.toWkt2(), PSEUDO_NORTHING);
        JsonObject conversion = JsonParser.parseString(spherical.toProjJson()).getAsJsonObject()
                .getAsJsonObject("conversion");
        assertEquals("Mercator (1SP) (Spherical)", conversion.getAsJsonObject("method").get("name").getAsString());
        assertCoordinates("EPSG:3785", PSEUDO_NORTHING);
        assertEquals("EPSG:3857", new Proj("EPSG:3785").toEpsgCode());

        assertThrows(IllegalArgumentException.class,
                () -> new Proj(projectedCrs("Mercator (1SP) (Spherical)", 9841, "")));

        String local = document.replace("\"parameters\":[]", "\"parameters\":["
                + "{\"name\":\"Scale factor at natural origin\",\"value\":0.5,\"unit\":\"unity\"},"
                + "{\"name\":\"False northing\",\"value\":1000,\"unit\":\"metre\"}]");
        for (String definition : List.of(local, new Proj(local).toWkt2())) {
            Point xy = Proj4.proj4("EPSG:4326", definition).forward(new Point(10, 40));
            assertEquals(EASTING * 0.5, xy.x, 1e-6);
            assertEquals(PSEUDO_NORTHING * 0.5 + 1000, xy.y, 1e-6);
        }
    }

    @Test
    void ordinaryMercatorUsesEllipsoidalLatitude() {
        Defs.set("SURVEY:merc", projectedCrs("Mercator (variant A)", 9804, ""));
        assertCoordinates("SURVEY:merc", ELLIPSOIDAL_NORTHING);
    }

    @Test
    void explicitEllipsoidalMercatorWithAConflictingLabelIsNotWebMercator() {
        String doc = projectedCrs("Mercator (variant A)", 9804,
                ",\"id\":{\"authority\":\"EPSG\",\"code\":3857}")
                .replace("Survey datum", "World Geodetic System 1984");
        assertNull(new Proj(doc).toEpsgCode());
        assertCoordinates(doc, ELLIPSOIDAL_NORTHING);
        Defs.set("EPSG:3857", doc);
        assertNull(new Proj("EPSG:3857").toEpsgCode());
        assertCoordinates("EPSG:3857", ELLIPSOIDAL_NORTHING);
    }

    @Test
    void exportedPseudoMercatorPreservesTheMethodWithoutAnAuthorityLookup() {
        Defs.set("EPSG:3857", "+proj=longlat +datum=WGS84");
        Defs.set("SURVEY:tiles", projectedCrs("Local method label", 1024, ""));
        Proj projection = new Proj("SURVEY:tiles");
        for (String definition : List.of(projection.toProjString(), projection.toWkt1(),
                projection.toWkt2(), projection.toProjJson())) {
            assertCoordinates(definition, PSEUDO_NORTHING);
        }
    }

    @Test
    void identifiesWgs84PseudoMercatorWithAndWithoutAnAssertedCode() {
        JsonObject json = JsonParser.parseString(projectedCrs(PSEUDO, 1024, "")
                .replace("Survey datum", "World Geodetic System 1984")).getAsJsonObject();
        String unlabelled = json.toString();
        JsonObject id = new JsonObject();
        id.addProperty("authority", "EPSG");
        id.addProperty("code", 3857);
        json.add("id", id);
        String wkt = new Proj(unlabelled).toWkt2();
        String labelledWkt = wkt.substring(0, wkt.length() - 1) + ",ID[\"EPSG\",3857]]";

        for (String definition : List.of(json.toString(), labelledWkt, unlabelled, wkt)) {
            Proj projection = new Proj(definition);
            assertEquals("EPSG:3857", projection.toEpsgCode(), definition);
            assertEquals(id, JsonParser.parseString(projection.toProjJson()).getAsJsonObject().get("id"));
            assertCoordinates(definition, PSEUDO_NORTHING);
        }
    }

    @Test
    void rejectsModifiedWebMercatorDefinitionsRegisteredUnder3857() {
        String foreignDatum = projectedCrs(PSEUDO, 1024, "");
        JsonObject document = JsonParser.parseString(foreignDatum
                .replace("Survey datum", "World Geodetic System 1984")).getAsJsonObject();
        JsonArray axes = document.getAsJsonObject("coordinate_system").getAsJsonArray("axis");
        JsonObject northing = axes.get(1).getAsJsonObject();
        northing.addProperty("unit", "foot");
        String mixedUnits = document.toString();
        northing.addProperty("unit", "metre");
        axes.add(JsonParser.parseString("{\"name\":\"Height\",\"abbreviation\":\"h\","
                + "\"direction\":\"up\",\"unit\":\"metre\"}"));

        String web = "+proj=webmerc +datum=WGS84 ";
        for (String definition : List.of(web + "+x_0=400", web + "+axis=neu", web + "+units=ft",
                foreignDatum, mixedUnits, document.toString())) {
            Defs.set("EPSG:3857", definition);
            Defs.alias("survey-tiles", "EPSG:3857");
            assertNull(new Proj("EPSG:3857").toEpsgCode(), definition);
            assertNull(new Proj("survey-tiles").toEpsgCode(), definition);
        }
    }

    private static void assertCoordinates(String definition, double northing) {
        Converter converter = Proj4.proj4("EPSG:4326", definition);
        Point xy = converter.forward(new Point(10, 40));
        assertEquals(EASTING, xy.x, 1e-6, definition);
        assertEquals(northing, xy.y, 1e-6, definition);
        Point ll = converter.inverse(new Point(EASTING, northing));
        assertEquals(10, ll.x, 1e-8, definition);
        assertEquals(40, ll.y, 1e-8, definition);
    }

    private static String projectedCrs(String method, int methodCode, String identifier) {
        return "{\"type\":\"ProjectedCRS\",\"name\":\"Survey grid\","
                + "\"base_crs\":{\"name\":\"Survey base\",\"datum\":{\"type\":\"GeodeticReferenceFrame\","
                + "\"name\":\"Survey datum\",\"ellipsoid\":{\"name\":\"Survey ellipsoid\","
                + "\"semi_major_axis\":6378137,\"inverse_flattening\":298.257223563}},"
                + "\"coordinate_system\":{\"subtype\":\"ellipsoidal\",\"axis\":["
                + "{\"name\":\"Longitude\",\"abbreviation\":\"L\",\"direction\":\"east\",\"unit\":\"degree\"},"
                + "{\"name\":\"Latitude\",\"abbreviation\":\"B\",\"direction\":\"north\",\"unit\":\"degree\"}]}},"
                + "\"conversion\":{\"name\":\"Survey conversion\",\"method\":{\"name\":\"" + method
                + "\",\"id\":{\"authority\":\"EPSG\",\"code\":" + methodCode + "}},\"parameters\":[]},"
                + "\"coordinate_system\":{\"subtype\":\"Cartesian\",\"axis\":["
                + "{\"name\":\"Easting\",\"abbreviation\":\"E\",\"direction\":\"east\",\"unit\":\"metre\"},"
                + "{\"name\":\"Northing\",\"abbreviation\":\"N\",\"direction\":\"north\",\"unit\":\"metre\"}]}"
                + identifier + "}";
    }
}
