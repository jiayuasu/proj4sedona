package org.datasyslab.proj4sedona.parser;

import org.datasyslab.proj4sedona.constants.Values;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.datasyslab.proj4sedona.projection.ProjectionParams;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The semi-major axis of a WKT2 ELLIPSOID is in the ellipsoid's own length unit. EPSG
 * defines a few ellipsoids in feet, and PROJ writes them so: read as metres they are
 * three times too large.
 */
class Wkt2EllipsoidUnitTest {

    private static final String FOOT_ELLIPSOID =
        "ELLIPSOID[\"Clarke 1880 (international foot)\",20926202,293.466307655635,";

    // projinfo EPSG:2066 -o WKT2:2019. Clarke 1858 is 20926348 Clarke's feet.
    private static final String MOUNT_DILLON_TOBAGO_GRID =
        "PROJCRS[\"Mount Dillon / Tobago Grid\",BASEGEOGCRS[\"Mount Dillon\",DATUM[\"Mount Dillon\""
            + ",ELLIPSOID[\"Clarke 1858\",20926348,294.260676369261,LENGTHUNIT[\"Clarke's foot\",0.3047"
            + "972654]]],PRIMEM[\"Greenwich\",0,ANGLEUNIT[\"degree\",0.0174532925199433]],ID[\"EPSG\",415"
            + "7]],CONVERSION[\"Tobago Grid\",METHOD[\"Cassini-Soldner\",ID[\"EPSG\",9806]],PARAMETER[\"La"
            + "titude of natural origin\",11.2521786111111,ANGLEUNIT[\"degree\",0.0174532925199433],ID"
            + "[\"EPSG\",8801]],PARAMETER[\"Longitude of natural origin\",-60.6860088888889,ANGLEUNIT[\""
            + "degree\",0.0174532925199433],ID[\"EPSG\",8802]],PARAMETER[\"False easting\",187500,LENGTH"
            + "UNIT[\"Clarke's link\",0.201166195164],ID[\"EPSG\",8806]],PARAMETER[\"False northing\",180"
            + "000,LENGTHUNIT[\"Clarke's link\",0.201166195164],ID[\"EPSG\",8807]]],CS[Cartesian,2],AXI"
            + "S[\"(E)\",east,ORDER[1],LENGTHUNIT[\"Clarke's link\",0.201166195164]],AXIS[\"(N)\",north,O"
            + "RDER[2],LENGTHUNIT[\"Clarke's link\",0.201166195164]],USAGE[SCOPE[\"Engineering survey,"
            + " topographic mapping.\"],AREA[\"Trinidad and Tobago - Tobago - onshore.\"],BBOX[11.08,-"
            + "60.9,11.41,-60.44]],ID[\"EPSG\",2066]]";

    @Test
    void readsTheAxisInItsLengthUnit() {
        ProjectionParams params = new Proj(geographic(
            FOOT_ELLIPSOID + "LENGTHUNIT[\"foot\",0.3048]]")).getParams();
        assertEquals(6378306.3696, params.a, 1e-6);
        assertEquals(293.466307655635, params.rf, 1e-9);
    }

    @Test
    void readsThePlainUnitKeywordOfWkt2015() {
        ProjectionParams params = new Proj(geographic(
            FOOT_ELLIPSOID + "UNIT[\"foot\",0.3048]]")).getParams();
        assertEquals(6378306.3696, params.a, 1e-6);
    }

    @Test
    void leavesAnAxisInMetresAlone() {
        ProjectionParams withUnit = new Proj(geographic(
            "ELLIPSOID[\"WGS 84\",6378137,298.257223563,LENGTHUNIT[\"metre\",1]]")).getParams();
        assertEquals(6378137.0, withUnit.a, 0.0);

        ProjectionParams withoutUnit = new Proj(geographic(
            "ELLIPSOID[\"WGS 84\",6378137,298.257223563]")).getParams();
        assertEquals(6378137.0, withoutUnit.a, 0.0);
    }

    @Test
    void projectsMountDillonTobagoGridOnClarke1858() {
        Proj tobago = new Proj(MOUNT_DILLON_TOBAGO_GRID);
        ProjectionParams params = tobago.getParams();
        // 20926348 Clarke's feet; PROJ's +a for EPSG:2066
        assertEquals(6378293.64520876, params.a, 1e-6);

        // cs2cs (PROJ 9.8.1) from the geographic CRS on the same ellipsoid gives
        // 179904.019734, 151310.206851 Clarke's links for 60.7W 11.2N. Read in metres,
        // the ellipsoid put this point more than 40 km away.
        Point projected = tobago.forward(new Point(-60.7 * Values.D2R, 11.2 * Values.D2R));
        assertEquals(179904.019734, projected.x / params.toMeter, 1e-3);
        assertEquals(151310.206851, projected.y / params.toMeter, 1e-3);
    }

    @Test
    void exportsTheAxisInMetresOnce() {
        Proj parsed = new Proj(MOUNT_DILLON_TOBAGO_GRID);
        Proj reparsed = new Proj(CRSSerializer.toWkt2(parsed));
        assertEquals(parsed.getParams().a, reparsed.getParams().a, 1e-6);
        assertEquals(6378293.64520876, reparsed.getParams().a, 1e-6);
    }

    @Test
    void agreesWithTheProjJsonForm() {
        // PROJJSON writes the same ellipsoid as a value with its unit, which was
        // already converted.
        String projJson = "{\"type\":\"GeographicCRS\",\"name\":\"Vanua Levu 1915\",\"datum\":{"
            + "\"type\":\"GeodeticReferenceFrame\",\"name\":\"Vanua Levu 1915\",\"ellipsoid\":{"
            + "\"name\":\"Clarke 1880 (international foot)\",\"semi_major_axis\":{\"value\":20926202,"
            + "\"unit\":{\"type\":\"LinearUnit\",\"name\":\"foot\",\"conversion_factor\":0.3048}},"
            + "\"inverse_flattening\":293.466307655635}},\"coordinate_system\":{\"subtype\":"
            + "\"ellipsoidal\",\"axis\":[{\"name\":\"Geodetic latitude\",\"abbreviation\":\"Lat\","
            + "\"direction\":\"north\",\"unit\":\"degree\"},{\"name\":\"Geodetic longitude\","
            + "\"abbreviation\":\"Lon\",\"direction\":\"east\",\"unit\":\"degree\"}]}}";
        double fromWkt2 = new Proj(geographic(
            FOOT_ELLIPSOID + "LENGTHUNIT[\"foot\",0.3048]]")).getParams().a;
        assertEquals(new Proj(projJson).getParams().a, fromWkt2, 1e-9);
    }

    private static String geographic(String ellipsoid) {
        return "GEOGCRS[\"Vanua Levu 1915\",DATUM[\"Vanua Levu 1915\"," + ellipsoid + "],"
            + "PRIMEM[\"Greenwich\",0,ANGLEUNIT[\"degree\",0.0174532925199433]],CS[ellipsoidal,2],"
            + "AXIS[\"geodetic latitude (Lat)\",north,ORDER[1],ANGLEUNIT[\"degree\",0.0174532925199433]],"
            + "AXIS[\"geodetic longitude (Lon)\",east,ORDER[2],ANGLEUNIT[\"degree\",0.0174532925199433]]]";
    }
}
