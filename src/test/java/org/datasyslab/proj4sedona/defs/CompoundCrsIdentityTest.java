package org.datasyslab.proj4sedona.defs;

import com.google.gson.Gson;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.parser.CRSSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A compound CRS is read as its horizontal CRS, and the vertical CRS is dropped. The code
 * it is looked up or registered under names the compound, so it stays the lookup key but
 * must not become the identity of the horizontal definition: an export identified as
 * EPSG:9707 (WGS 84 + EGM96 height) with two axes would tell a reader that trusts the id
 * that its heights are EGM96 heights.
 *
 * <p>The definitions are PROJ 9.8.1's, unedited ({@code projinfo -q -o <format> EPSG:<code>}).</p>
 */
class CompoundCrsIdentityTest {

    // EPSG:9707, WGS 84 + EGM96 height
    private static final String WGS84_EGM96_PROJJSON =
        "{\"$schema\":\"https://proj.org/schemas/v0.7/projjson.schema.json\",\"type\":\"CompoundCRS\""
        + ",\"name\":\"WGS 84 + EGM96 height\",\"components\":[{\"type\":\"GeographicCRS\",\"name\":\"WGS 84"
        + "\",\"datum_ensemble\":{\"name\":\"World Geodetic System 1984 ensemble\",\"members\":[{\"name\":"
        + "\"World Geodetic System 1984 (Transit)\",\"id\":{\"authority\":\"EPSG\",\"code\":1166}},{\"name"
        + "\":\"World Geodetic System 1984 (G730)\",\"id\":{\"authority\":\"EPSG\",\"code\":1152}},{\"name\""
        + ":\"World Geodetic System 1984 (G873)\",\"id\":{\"authority\":\"EPSG\",\"code\":1153}},{\"name\":"
        + "\"World Geodetic System 1984 (G1150)\",\"id\":{\"authority\":\"EPSG\",\"code\":1154}},{\"name\":"
        + "\"World Geodetic System 1984 (G1674)\",\"id\":{\"authority\":\"EPSG\",\"code\":1155}},{\"name\":"
        + "\"World Geodetic System 1984 (G1762)\",\"id\":{\"authority\":\"EPSG\",\"code\":1156}},{\"name\":"
        + "\"World Geodetic System 1984 (G2139)\",\"id\":{\"authority\":\"EPSG\",\"code\":1309}},{\"name\":"
        + "\"World Geodetic System 1984 (G2296)\",\"id\":{\"authority\":\"EPSG\",\"code\":1383}}],\"ellips"
        + "oid\":{\"name\":\"WGS 84\",\"semi_major_axis\":6378137,\"inverse_flattening\":298.257223563},"
        + "\"accuracy\":\"2.0\",\"id\":{\"authority\":\"EPSG\",\"code\":6326}},\"coordinate_system\":{\"subtyp"
        + "e\":\"ellipsoidal\",\"axis\":[{\"name\":\"Geodetic latitude\",\"abbreviation\":\"Lat\",\"direction"
        + "\":\"north\",\"unit\":\"degree\"},{\"name\":\"Geodetic longitude\",\"abbreviation\":\"Lon\",\"direct"
        + "ion\":\"east\",\"unit\":\"degree\"}]}},{\"type\":\"VerticalCRS\",\"name\":\"EGM96 height\",\"datum\":"
        + "{\"type\":\"VerticalReferenceFrame\",\"name\":\"EGM96 geoid\"},\"coordinate_system\":{\"subtype"
        + "\":\"vertical\",\"axis\":[{\"name\":\"Gravity-related height\",\"abbreviation\":\"H\",\"direction\""
        + ":\"up\",\"unit\":\"metre\"}]}}],\"scope\":\"Spatial referencing.\",\"area\":\"World.\",\"bbox\":{\"so"
        + "uth_latitude\":-90,\"west_longitude\":-180,\"north_latitude\":90,\"east_longitude\":180},\"i"
        + "d\":{\"authority\":\"EPSG\",\"code\":9707}}";
    private static final String WGS84_EGM96_WKT2 =
        "COMPOUNDCRS[\"WGS 84 + EGM96 height\",GEOGCRS[\"WGS 84\",ENSEMBLE[\"World Geodetic System"
        + " 1984 ensemble\",MEMBER[\"World Geodetic System 1984 (Transit)\"],MEMBER[\"World Geodeti"
        + "c System 1984 (G730)\"],MEMBER[\"World Geodetic System 1984 (G873)\"],MEMBER[\"World Geo"
        + "detic System 1984 (G1150)\"],MEMBER[\"World Geodetic System 1984 (G1674)\"],MEMBER[\"Wor"
        + "ld Geodetic System 1984 (G1762)\"],MEMBER[\"World Geodetic System 1984 (G2139)\"],MEMBE"
        + "R[\"World Geodetic System 1984 (G2296)\"],ELLIPSOID[\"WGS 84\",6378137,298.257223563,LEN"
        + "GTHUNIT[\"metre\",1]],ENSEMBLEACCURACY[2.0]],PRIMEM[\"Greenwich\",0,ANGLEUNIT[\"degree\",0"
        + ".0174532925199433]],CS[ellipsoidal,2],AXIS[\"geodetic latitude (Lat)\",north,ORDER[1],"
        + "ANGLEUNIT[\"degree\",0.0174532925199433]],AXIS[\"geodetic longitude (Lon)\",east,ORDER[2"
        + "],ANGLEUNIT[\"degree\",0.0174532925199433]]],VERTCRS[\"EGM96 height\",VDATUM[\"EGM96 geoi"
        + "d\"],CS[vertical,1],AXIS[\"gravity-related height (H)\",up,LENGTHUNIT[\"metre\",1]]],USAG"
        + "E[SCOPE[\"Spatial referencing.\"],AREA[\"World.\"],BBOX[-90,-180,90,180]],ID[\"EPSG\",9707"
        + "]]";
    private static final String WGS84_EGM96_WKT1 =
        "COMPD_CS[\"WGS 84 + EGM96 height\",GEOGCS[\"WGS 84\",DATUM[\"WGS_1984\",SPHEROID[\"WGS 84\","
        + "6378137,298.257223563,AUTHORITY[\"EPSG\",\"7030\"]],AUTHORITY[\"EPSG\",\"6326\"]],PRIMEM[\"Gr"
        + "eenwich\",0,AUTHORITY[\"EPSG\",\"8901\"]],UNIT[\"degree\",0.0174532925199433,AUTHORITY[\"EPS"
        + "G\",\"9122\"]],AUTHORITY[\"EPSG\",\"4326\"]],VERT_CS[\"EGM96 height\",VERT_DATUM[\"EGM96 geoid"
        + "\",2005,AUTHORITY[\"EPSG\",\"5171\"]],UNIT[\"metre\",1,AUTHORITY[\"EPSG\",\"9001\"]],AXIS[\"Grav"
        + "ity-related height\",UP],AUTHORITY[\"EPSG\",\"5773\"]],AUTHORITY[\"EPSG\",\"9707\"]]";
    // EPSG:7405, OSGB36 / British National Grid + ODN height
    private static final String BNG_ODN_WKT2 =
        "COMPOUNDCRS[\"OSGB36 / British National Grid + ODN height\",PROJCRS[\"OSGB36 / British "
        + "National Grid\",BASEGEOGCRS[\"OSGB36\",DATUM[\"Ordnance Survey of Great Britain 1936\",EL"
        + "LIPSOID[\"Airy 1830\",6377563.396,299.3249646,LENGTHUNIT[\"metre\",1]]],PRIMEM[\"Greenwic"
        + "h\",0,ANGLEUNIT[\"degree\",0.0174532925199433]],ID[\"EPSG\",4277]],CONVERSION[\"British Na"
        + "tional Grid\",METHOD[\"Transverse Mercator\",ID[\"EPSG\",9807]],PARAMETER[\"Latitude of na"
        + "tural origin\",49,ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8801]],PARAMETER[\""
        + "Longitude of natural origin\",-2,ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",880"
        + "2]],PARAMETER[\"Scale factor at natural origin\",0.9996012717,SCALEUNIT[\"unity\",1],ID["
        + "\"EPSG\",8805]],PARAMETER[\"False easting\",400000,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8806]"
        + "],PARAMETER[\"False northing\",-100000,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8807]]],CS[Cart"
        + "esian,2],AXIS[\"(E)\",east,ORDER[1],LENGTHUNIT[\"metre\",1]],AXIS[\"(N)\",north,ORDER[2],L"
        + "ENGTHUNIT[\"metre\",1]]],VERTCRS[\"ODN height\",VDATUM[\"Ordnance Datum Newlyn\"],CS[verti"
        + "cal,1],AXIS[\"gravity-related height (H)\",up,LENGTHUNIT[\"metre\",1]]],USAGE[SCOPE[\"Eng"
        + "ineering survey, topographic mapping.\"],AREA[\"United Kingdom (UK) - Great Britain on"
        + "shore - England and Wales - mainland; Scotland - mainland and Inner Hebrides.\"],BBOX"
        + "[49.93,-7.06,58.71,1.8]],ID[\"EPSG\",7405]]";

    @BeforeEach
    void useAnOfflineRegistry() {
        Defs.reset();
        Defs.globals();
        Defs.removeProvider("spatialreference.org");
    }

    @AfterEach
    void resetRegistry() {
        Defs.reset();
    }

    @Test
    void providerLookupKeepsTheHorizontalIdentity() {
        Defs.registerProvider(new CRSProvider() {
            @Override
            public String getName() {
                return "compound-test";
            }

            @Override
            public CRSResult resolve(String authority, String code) {
                return "EPSG".equalsIgnoreCase(authority) && "9707".equals(code)
                    ? CRSResult.projJson(WGS84_EGM96_PROJJSON) : null;
            }
        }, 150);

        assertIsWgs84NotTheCompound(new Proj("EPSG:9707"));
        assertTrue(Defs.has("EPSG:9707"), "the compound code stays the lookup key");
    }

    @Test
    void registrationAsAStringKeepsTheHorizontalIdentity() {
        for (String definition : new String[] {
                WGS84_EGM96_PROJJSON, WGS84_EGM96_WKT2, WGS84_EGM96_WKT1}) {
            Defs.set("EPSG:9707", definition);
            assertIsWgs84NotTheCompound(new Proj("EPSG:9707"));
            assertTrue(Defs.has("EPSG:9707"), "the compound code stays the lookup key");
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void registrationAsAProjJsonMapKeepsTheHorizontalIdentity() {
        Defs.set("EPSG:9707", new Gson().fromJson(WGS84_EGM96_PROJJSON, Map.class));
        assertIsWgs84NotTheCompound(new Proj("EPSG:9707"));
    }

    @Test
    void lookupExportsWhatDirectImportExports() {
        Proj direct = new Proj(BNG_ODN_WKT2);
        Defs.set("EPSG:7405", BNG_ODN_WKT2);
        Proj lookedUp = new Proj("EPSG:7405");

        // The horizontal CRS is OSGB36 / British National Grid; no part of it is EPSG:7405
        assertEquals("OSGB36 / British National Grid", lookedUp.getParams().srsCode);
        assertEquals(CRSSerializer.toEpsgCode(direct), CRSSerializer.toEpsgCode(lookedUp));
        assertEquals(CRSSerializer.toWkt2(direct), CRSSerializer.toWkt2(lookedUp));
        assertEquals(CRSSerializer.toProjJson(direct), CRSSerializer.toProjJson(lookedUp));
        assertFalse(CRSSerializer.toProjJson(lookedUp).contains("7405"));
    }

    @Test
    void aRegisteredCodeStillIdentifiesAnOrdinaryDefinition() {
        Defs.set("EPSG:990001", "+proj=longlat +datum=WGS84 +no_defs");
        assertEquals("EPSG:990001", Defs.get("EPSG:990001").getSrsCode());
    }

    private static void assertIsWgs84NotTheCompound(Proj proj) {
        assertNotNull(proj);
        assertEquals("longlat", proj.getParams().projName);
        assertEquals("EPSG:4326", CRSSerializer.toEpsgCode(proj));

        String projJson = CRSSerializer.toProjJson(proj);
        assertTrue(projJson.contains("GeographicCRS"), projJson);
        assertFalse(projJson.contains("9707"), projJson);
        assertFalse(CRSSerializer.toWkt2(proj).contains("9707"));
        assertFalse(CRSSerializer.toWkt1(proj).contains("9707"));
        assertFalse(CRSSerializer.toProjString(proj).contains("9707"));
    }
}
