package org.datasyslab.proj4sedona.projection;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.core.ProjectionDef;
import org.datasyslab.proj4sedona.parser.CRSSerializer;
import org.datasyslab.proj4sedona.parser.ProjString;
import org.datasyslab.proj4sedona.parser.WktParser;
import org.datasyslab.proj4sedona.transform.Converter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Guam projection: {@code +proj=aeqd +guam}, EPSG method 9831, used by EPSG:3993
 * (Guam 1963 / Guam SPCS).
 *
 * <p>The points marked proj4js are the test points of proj4js d9b3d0c and 4db3f2a. Every
 * expected value was computed with PROJ 9.8.1: {@code cs2cs} from the geographic CRS of
 * the same ellipsoid, or {@code proj} and {@code proj -I} where a comment says so.</p>
 */
class GuamProjectionTest {

    private static final String WGS84 = "+proj=longlat +datum=WGS84 +no_defs";

    /** The projection of EPSG:3993, without its datum shift. */
    private static final String GUAM_SPCS =
        "+proj=aeqd +guam +lat_0=13.4724663527778 +lon_0=144.748750705556 +x_0=50000 "
            + "+y_0=50000 +ellps=clrk66 +units=m +no_defs";
    private static final String PLAIN = GUAM_SPCS.replace("+proj=aeqd +guam", "+proj=aeqd");

    /** proj4js's EPSG:3993: the WKT2 of EPSG without the identifier of its base CRS. */
    private static final String GUAM_SPCS_WKT2 =
        "PROJCRS[\"Guam 1963 / Guam SPCS\",BASEGEOGCRS[\"Guam 1963\",DATUM[\"Guam 1963\","
            + "ELLIPSOID[\"Clarke 1866\",6378206.4,294.978698213898,LENGTHUNIT[\"metre\",1]]],"
            + "PRIMEM[\"Greenwich\",0,ANGLEUNIT[\"degree\",0.0174532925199433]]],"
            + "CONVERSION[\"Guam SPCS\",METHOD[\"Guam Projection\",ID[\"EPSG\",9831]],"
            + "PARAMETER[\"Latitude of natural origin\",13.4724663527778,"
            + "ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8801]],"
            + "PARAMETER[\"Longitude of natural origin\",144.748750705556,"
            + "ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8802]],"
            + "PARAMETER[\"False easting\",50000,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8806]],"
            + "PARAMETER[\"False northing\",50000,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8807]]],"
            + "CS[Cartesian,2],AXIS[\"easting (X)\",east,ORDER[1],LENGTHUNIT[\"metre\",1]],"
            + "AXIS[\"northing (Y)\",north,ORDER[2],LENGTHUNIT[\"metre\",1]],"
            + "USAGE[SCOPE[\"Cadastre, engineering survey, topographic mapping (large and "
            + "medium scale).\"],AREA[\"Guam - onshore.\"],BBOX[13.18,144.58,13.7,145.01]],"
            + "ID[\"EPSG\",3993]]";

    @BeforeEach
    void setUp() {
        ProjectionRegistry.reset();
        ProjectionRegistry.start();
    }

    @Test
    void projectsTheProj4jsPoints() {
        assertPoint(GUAM_SPCS, 145.01, 13.7, 78260.398752, 75187.121677, 1e-2, 1e-9);
        assertPoint(GUAM_SPCS_WKT2, 144.65, 13.25, 39297.740978, 25391.286938, 1e-2, 1e-9);
    }

    @Test
    void agreesWithProjToTheMicrometre() {
        assertPoint(GUAM_SPCS, 145.01, 13.7, 78260.398752, 75187.121677, 1e-6, 1e-9);
        assertPoint(GUAM_SPCS, 144.65, 13.25, 39297.740978, 25391.286938, 1e-6, 1e-9);
        // The origin maps to the false origin
        assertPoint(GUAM_SPCS, 144.748750705556, 13.4724663527778, 50000, 50000, 1e-6, 1e-9);
    }

    @Test
    void projectsAroundASouthernOriginOnAnotherEllipsoid() {
        String southern = "+proj=aeqd +guam +lat_0=-20.5 +lon_0=-70.25 +x_0=1000 +y_0=-2000 "
            + "+ellps=WGS84 +units=m +no_defs";

        assertPoint(southern, -70, -20, 27161.771577, 53334.193824, 1e-6, 1e-9);
        assertPoint(southern, -70.6, -21, -35389.640427, -57396.731024, 1e-6, 1e-9);
        assertPoint(southern, -69.9, -20.9, 37413.822737, -46324.938359, 1e-6, 1e-9);
        assertPoint(southern, -70.25, -20.5, 1000, -2000, 1e-6, 1e-9);
    }

    @Test
    void projectsAroundAnOriginOnTheEquator() {
        String equatorial = "+proj=aeqd +guam +lat_0=0 +lon_0=10 +ellps=GRS80 +units=m +no_defs";

        assertPoint(equatorial, 10.4, 0.3, 44527.190027, 33173.099611, 1e-6, 1e-9);
        assertPoint(equatorial, 9.5, -0.6, -55656.713966, -66347.132897, 1e-6, 1e-9);
    }

    @Test
    void writesItsCoordinatesInTheUnitOfTheCrs() {
        // The false origin stays in metres, the coordinates are in US survey feet
        String feet = GUAM_SPCS.replace("+units=m", "+units=us-ft");

        assertPoint(feet, 144.9, 13.6, 217742.816531, 210347.239039, 1e-6, 1e-9);
        assertPoint(feet, 144.6, 13.3, 111161.890098, 101460.780260, 1e-6, 1e-9);
    }

    @Test
    void theInverseIsThreeIterationsAsInProj() {
        // Hundreds of kilometres from the origin the three iterations of PROJ's inverse
        // no longer return the point exactly. proj and proj -I give these values.
        Converter guam = Proj4.proj4(WGS84, GUAM_SPCS);

        Point north = guam.forward(new Point(150, 20));
        Point south = guam.forward(new Point(140, 5));
        assertEquals(599536.306823, north.x, 1e-6);
        assertEquals(780958.969205, north.y, 1e-6);
        assertEquals(-476636.188266, south.x, 1e-6);
        assertEquals(-885136.388622, south.y, 1e-6);

        Point northBack = guam.inverse(new Point(599536.306823, 780958.969205));
        Point southBack = guam.inverse(new Point(-476636.188266, -885136.388622));
        assertEquals(150.0000000382, northBack.x, 1e-9);
        assertEquals(20.0000004740, northBack.y, 1e-9);
        assertEquals(140.0000000076, southBack.x, 1e-9);
        assertEquals(4.9999996426, southBack.y, 1e-9);
    }

    @Test
    void differsFromThePlainAzimuthalEquidistant() {
        // proj +proj=aeqd, without +guam
        assertPoint(PLAIN, 145.01, 13.7, 78260.467153, 75186.955979, 1e-4, 1e-9);
    }

    @Test
    void theFlagAppliesOnPresence() {
        // cs2cs and projinfo read +guam with any value as the Guam projection
        for (String flag : new String[] {"+guam", "+guam=t", "+guam=true", "+guam=f"}) {
            assertPoint(PLAIN.replace("+proj=aeqd", "+proj=aeqd " + flag),
                145.01, 13.7, 78260.398752, 75187.121677, 1e-6, 1e-9);
        }
        assertEquals(Boolean.TRUE, ProjString.parse(GUAM_SPCS).getGuam());
        assertEquals(null, ProjString.parse(PLAIN).getGuam());
    }

    @Test
    void theFlagIsIgnoredWhenTheEccentricityIsZero() {
        // proj4js: "should ignore +guam when the eccentricity is zero"
        String sphere = PLAIN.replace("+ellps=clrk66", "+ellps=clrk66 +R_A");
        String guamOnSphere = sphere.replace("+proj=aeqd", "+proj=aeqd +guam");
        Converter plain = Proj4.proj4(WGS84, sphere);
        Converter guam = Proj4.proj4(WGS84, guamOnSphere);

        Point forward = guam.forward(new Point(145.01, 13.7));
        Point expectedForward = plain.forward(new Point(145.01, 13.7));
        assertEquals(expectedForward.x, forward.x, 0.0);
        assertEquals(expectedForward.y, forward.y, 0.0);
        Point inverse = guam.inverse(new Point(78260.4, 75187.1));
        Point expectedInverse = plain.inverse(new Point(78260.4, 75187.1));
        assertEquals(expectedInverse.x, inverse.x, 0.0);
        assertEquals(expectedInverse.y, inverse.y, 0.0);

        // proj +proj=aeqd +guam ... +ellps=clrk66 +R_A, the same with and without +guam
        assertEquals(78223.166121, forward.x, 1e-6);
        assertEquals(75315.649858, forward.y, 1e-6);
        // and on a sphere given by its radius
        assertPoint("+proj=aeqd +guam +lat_0=13.4724663527778 +lon_0=144.748750705556 "
            + "+x_0=50000 +y_0=50000 +R=6370997 +units=m +no_defs",
            145.01, 13.7, 78223.165054, 75315.648901, 1e-6, 1e-9);
    }

    @Test
    void theMethodNamesAreRegistered() {
        assertTrue(ProjectionRegistry.get("Guam_Projection") instanceof AzimuthalEquidistant);
        assertTrue(ProjectionRegistry.get("Guam Projection") instanceof AzimuthalEquidistant);
        assertEquals("aeqd", ProjectionRegistry.resolveProjCode("Guam Projection"));
    }

    @Test
    void readsEveryFormProjWritesForEpsg3993() {
        // cs2cs EPSG:4675 EPSG:3993
        assertEquals(5, ProjCrsExports.formats("EPSG:3993").size());
        for (String format : ProjCrsExports.formats("EPSG:3993")) {
            ProjCrsExports.assertPoint("EPSG:3993", format,
                145.01, 13.7, 78260.398752, 75187.121677, 1e-6, 1e-9);
            ProjCrsExports.assertPoint("EPSG:3993", format,
                144.65, 13.25, 39297.740978, 25391.286938, 1e-6, 1e-9);
        }
        // PROJ has no WKT1 form of the method
        assertFalse(ProjCrsExports.has("EPSG:3993", ProjCrsExports.WKT1_GDAL));
        assertFalse(ProjCrsExports.has("EPSG:3993", ProjCrsExports.WKT1_ESRI));
    }

    @Test
    void theSimplifiedWkt2ReadsTheSameDefinitionAsTheFullOne() {
        ProjectionDef full = WktParser.parse(
            ProjCrsExports.get("EPSG:3993", ProjCrsExports.WKT2));
        ProjectionDef simplified = WktParser.parse(
            ProjCrsExports.get("EPSG:3993", ProjCrsExports.WKT2_SIMPLIFIED));

        assertEquals("Guam Projection", simplified.getProjName());
        assertEquals(full.getProjName(), simplified.getProjName());
        assertEquals(Math.toRadians(13.4724663527778), simplified.getLat0(), 1e-15);
        assertEquals(full.getLat0(), simplified.getLat0(), 0.0);
        assertEquals(full.getLong0(), simplified.getLong0(), 0.0);
        assertEquals(50000.0, simplified.getX0(), 0.0);
        assertEquals(50000.0, simplified.getY0(), 0.0);
        assertEquals(full.getA(), simplified.getA(), 0.0);
        assertEquals(full.getRf(), simplified.getRf(), 0.0);
    }

    @Test
    void readsTheMethodFromWkt1() {
        // Neither GDAL nor Esri has a WKT1 name for the method; proj4js registers this one
        String geographic = "GEOGCS[\"Guam 1963\",DATUM[\"Guam_1963\","
            + "SPHEROID[\"Clarke 1866\",6378206.4,294.978698213898]],PRIMEM[\"Greenwich\",0],"
            + "UNIT[\"degree\",0.0174532925199433]]";
        String natural = "PROJCS[\"Guam 1963 / Guam SPCS\"," + geographic
            + ",PROJECTION[\"Guam_Projection\"],"
            + "PARAMETER[\"latitude_of_origin\",13.4724663527778],"
            + "PARAMETER[\"central_meridian\",144.748750705556],"
            + "PARAMETER[\"false_easting\",50000],PARAMETER[\"false_northing\",50000],"
            + "UNIT[\"metre\",1]]";
        String centre = natural.replace("latitude_of_origin", "latitude_of_center")
            .replace("central_meridian", "longitude_of_center");

        assertPoint(natural, 145.01, 13.7, 78260.398752, 75187.121677, 1e-6, 1e-9);
        assertPoint(centre, 145.01, 13.7, 78260.398752, 75187.121677, 1e-6, 1e-9);
    }

    @Test
    void exportsAsGuamAndRoundTrips() {
        Proj original = new Proj(GUAM_SPCS);
        String projString = CRSSerializer.toProjString(original);
        String wkt2 = CRSSerializer.toWkt2(original);
        String projJson = CRSSerializer.toProjJson(original, false);

        assertTrue(projString.startsWith("+proj=aeqd "), projString);
        assertTrue(projString.contains(" +guam"), projString);
        assertTrue(wkt2.contains("METHOD[\"Guam Projection\"]"), wkt2);
        assertTrue(projJson.contains("\"method\":{\"name\":\"Guam Projection\"}"), projJson);
        for (String exported : new String[] {projString, wkt2, projJson}) {
            assertPoint(exported, 145.01, 13.7, 78260.398752, 75187.121677, 1e-6, 1e-9);
            assertPoint(exported, 144.65, 13.25, 39297.740978, 25391.286938, 1e-6, 1e-9);
            assertTrue(CRSSerializer.toProjString(new Proj(exported)).contains(" +guam"),
                exported);
        }
    }

    @Test
    void theFlagOfAnInnerProjectionSurvivesTheExport() {
        // ob_tran hands +guam to its inner projection. proj and cs2cs give this point,
        // and (81358.037273, -4903889.035150) without the flag.
        String oblique = GUAM_SPCS.replace("+proj=aeqd +guam",
            "+proj=ob_tran +o_proj=aeqd +guam +o_lat_p=45 +o_lon_p=0");
        assertPoint(oblique, 145.01, 13.7, 78280.905852, -4903924.571441, 1e-6, 1e-9);

        String exported = CRSSerializer.toProjString(new Proj(oblique));

        assertTrue(exported.contains(" +o_proj=aeqd "), exported);
        assertTrue(exported.contains(" +guam"), exported);
        assertPoint(exported, 145.01, 13.7, 78280.905852, -4903924.571441, 1e-6, 1e-9);
        // and the plain inner projection gains no flag
        String plain = CRSSerializer.toProjString(new Proj(oblique.replace(" +guam", "")));
        assertFalse(plain.contains("guam"), plain);
        assertPoint(plain, 145.01, 13.7, 81358.037273, -4903889.035150, 1e-4, 1e-9);
    }

    @Test
    void aDefinitionReadFromWkt2ExportsAsGuam() {
        Proj fromWkt2 = new Proj(GUAM_SPCS_WKT2);

        assertTrue(CRSSerializer.toProjString(fromWkt2).contains("+proj=aeqd"));
        assertTrue(CRSSerializer.toProjString(fromWkt2).contains(" +guam"));
        assertTrue(CRSSerializer.toWkt2(fromWkt2).contains("METHOD[\"Guam Projection\"]"));
        assertTrue(CRSSerializer.toProjJson(fromWkt2, false)
            .contains("\"name\":\"Guam Projection\""));
    }

    @Test
    void wkt1RejectsTheGuamProjection() {
        // WKT1 has no Guam method, and PROJ refuses this export too. Writing
        // Azimuthal_Equidistant would be another projection.
        Proj original = new Proj(GUAM_SPCS);

        UnsupportedOperationException rejected = assertThrows(
            UnsupportedOperationException.class, () -> CRSSerializer.toWkt1(original));
        assertTrue(rejected.getMessage().contains("Guam"), rejected.getMessage());
    }

    @Test
    void thePlainProjectionStillExportsAsItself() {
        Proj plain = new Proj(PLAIN);

        assertFalse(CRSSerializer.toProjString(plain).contains("guam"));
        assertTrue(CRSSerializer.toWkt1(plain).contains("PROJECTION[\"Azimuthal Equidistant\"]"));
        assertTrue(CRSSerializer.toWkt2(plain).contains("METHOD[\"Azimuthal Equidistant\"]"));
        assertFalse(CRSSerializer.toProjJson(plain, false).contains("Guam"));
    }

    @Test
    void onASphereItExportsAsThePlainProjectionItIs() {
        // projinfo writes "+proj=aeqd +guam +R=6370997" back without +guam, and as the
        // method Azimuthal Equidistant
        Proj sphere = new Proj("+proj=aeqd +guam +lat_0=13 +lon_0=144 +R=6370997 +units=m");

        assertFalse(CRSSerializer.toProjString(sphere).contains("guam"));
        assertTrue(CRSSerializer.toWkt1(sphere).contains("PROJECTION[\"Azimuthal Equidistant\"]"));
        assertTrue(CRSSerializer.toWkt2(sphere).contains("METHOD[\"Azimuthal Equidistant\"]"));
    }

    private static void assertPoint(String def, double lon, double lat, double x, double y,
                                    double xyTolerance, double llTolerance) {
        Converter converter = Proj4.proj4(WGS84, def);
        Point xy = converter.forward(new Point(lon, lat));
        assertEquals(x, xy.x, xyTolerance, "easting of " + def);
        assertEquals(y, xy.y, xyTolerance, "northing of " + def);
        Point ll = converter.inverse(new Point(x, y));
        assertEquals(lon, ll.x, llTolerance, "longitude of " + def);
        assertEquals(lat, ll.y, llTolerance, "latitude of " + def);
    }
}
