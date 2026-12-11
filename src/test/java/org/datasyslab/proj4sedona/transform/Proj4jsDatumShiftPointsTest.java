package org.datasyslab.proj4sedona.transform;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The datum-shift test points proj4js added to test/testData.js together with the
 * registry changes between 7b94f6b and eeb627c. Each CRS names its datum only through
 * its base CRS id, so the coordinates depend on the generated registry record: the
 * code, coordinates and tolerances are upstream's.
 */
class Proj4jsDatumShiftPointsTest {

    private static final Proj WGS84 = Proj4.projection("WGS84");

    /** ED50 to WGS 84: the registry now carries the shift with the best known accuracy. */
    @Test
    void ed50UtmZone31N() {
        assertPoint(
                "PROJCRS[\"ED50 / UTM zone 31N\",BASEGEOGCRS[\"ED50\",DATUM[\"European Datum 1950\",ELLIPSO"
                    + "ID[\"International 1924\",6378388,297,LENGTHUNIT[\"metre\",1]]],PRIMEM[\"Greenwich\",0,ANG"
                    + "LEUNIT[\"degree\",0.0174532925199433]],ID[\"EPSG\",4230]],CONVERSION[\"UTM zone 31N\",METH"
                    + "OD[\"Transverse Mercator\",ID[\"EPSG\",9807]],PARAMETER[\"Latitude of natural origin\",0,A"
                    + "NGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8801]],PARAMETER[\"Longitude of natur"
                    + "al origin\",3,ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8802]],PARAMETER[\"Scal"
                    + "e factor at natural origin\",0.9996,SCALEUNIT[\"unity\",1],ID[\"EPSG\",8805]],PARAMETER[\""
                    + "False easting\",500000,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8806]],PARAMETER[\"False northi"
                    + "ng\",0,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8807]]],CS[Cartesian,2],AXIS[\"(E)\",east,ORDER["
                    + "1],LENGTHUNIT[\"metre\",1]],AXIS[\"(N)\",north,ORDER[2],LENGTHUNIT[\"metre\",1]],USAGE[SCO"
                    + "PE[\"Engineering survey, topographic mapping.\"],AREA[\"Europe - between 0\u00b0E and 6\u00b0E - "
                    + "Andorra; Denmark (North Sea); France - offshore; Germany - offshore; Netherlands - o"
                    + "ffshore; Norway including Svalbard - onshore and offshore; Spain - onshore (mainland"
                    + " and Balearic Islands); United Kingdom - offshore UKCS.\"],BBOX[38.56,0,82.45,6]],ID["
                    + "\"EPSG\",23031]]",
                2.0, 55.0,
                436123.95291935717, 6095460.583841218,
                1e-2, 1e-6);
    }

    /** Guam 1963 to WGS 84. */
    @Test
    void guam1963() {
        assertPoint(
                "GEOGCRS[\"Guam 1963\",DATUM[\"Guam 1963\",ELLIPSOID[\"Clarke 1866\",6378206.4,294.97869821"
                    + "3898,LENGTHUNIT[\"metre\",1]]],PRIMEM[\"Greenwich\",0,ANGLEUNIT[\"degree\",0.0174532925199"
                    + "433]],CS[ellipsoidal,2],AXIS[\"geodetic latitude (Lat)\",north,ORDER[1],ANGLEUNIT[\"deg"
                    + "ree\",0.0174532925199433]],AXIS[\"geodetic longitude (Lon)\",east,ORDER[2],ANGLEUNIT[\"d"
                    + "egree\",0.0174532925199433]],USAGE[SCOPE[\"Cadastre, engineering survey, topographic m"
                    + "apping.\"],AREA[\"Guam - onshore. Northern Mariana Islands - onshore.\"],BBOX[13.18,144"
                    + ".58,20.61,146.12]],ID[\"EPSG\",4675],REMARK[\"Replaced by NAD83(HARN) alias Guam Geodet"
                    + "ic Network 1993 (CRS code 4152) from 1995.\"]]",
                144.75, 13.45,
                144.7475967428, 13.4485638406,
                1e-6, 1e-6);
    }

    /** Palestine 1923 to WGS 84, a seven-parameter shift. */
    @Test
    void palestine1923PalestineBelt() {
        assertPoint(
                "PROJCRS[\"Palestine 1923 / Palestine Belt\",BASEGEOGCRS[\"Palestine 1923\",DATUM[\"Palest"
                    + "ine 1923\",ELLIPSOID[\"Clarke 1880 (Benoit)\",6378300.789,293.466315538981,LENGTHUNIT[\""
                    + "metre\",1]]],PRIMEM[\"Greenwich\",0,ANGLEUNIT[\"degree\",0.0174532925199433]],ID[\"EPSG\",4"
                    + "281]],CONVERSION[\"Palestine Belt\",METHOD[\"Transverse Mercator\",ID[\"EPSG\",9807]],PARA"
                    + "METER[\"Latitude of natural origin\",31.7340969444444,ANGLEUNIT[\"degree\",0.01745329251"
                    + "99433],ID[\"EPSG\",8801]],PARAMETER[\"Longitude of natural origin\",35.2120805555556,ANG"
                    + "LEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8802]],PARAMETER[\"Scale factor at natu"
                    + "ral origin\",1,SCALEUNIT[\"unity\",1],ID[\"EPSG\",8805]],PARAMETER[\"False easting\",170251"
                    + ".555,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8806]],PARAMETER[\"False northing\",1126867.909,L"
                    + "ENGTHUNIT[\"metre\",1],ID[\"EPSG\",8807]]],CS[Cartesian,2],AXIS[\"(E)\",east,ORDER[1],LENG"
                    + "THUNIT[\"metre\",1]],AXIS[\"(N)\",north,ORDER[2],LENGTHUNIT[\"metre\",1]],USAGE[SCOPE[\"Eng"
                    + "ineering survey, topographic mapping.\"],AREA[\"Israel - onshore; Jordan; Palestine - "
                    + "onshore.\"],BBOX[29.18,34.17,33.38,39.31]],ID[\"EPSG\",28192]]",
                35.2, 31.78,
                169034.799975744, 1131921.485691935,
                1e-2, 1e-6);
    }

    /** Fiji 1986 to WGS 84 (1): rx = 0 but rz and scale set, so the rotations must be kept. */
    @Test
    void fiji1986FijiMapGrid() {
        assertPoint(
                "PROJCRS[\"Fiji 1986 / Fiji Map Grid\",BASEGEOGCRS[\"Fiji 1986\",DATUM[\"Fiji Geodetic Dat"
                    + "um 1986\",ELLIPSOID[\"WGS 72\",6378135,298.26,LENGTHUNIT[\"metre\",1]]],PRIMEM[\"Greenwich"
                    + "\",0,ANGLEUNIT[\"degree\",0.0174532925199433]],ID[\"EPSG\",4720]],CONVERSION[\"Fiji Map Gr"
                    + "id\",METHOD[\"Transverse Mercator\",ID[\"EPSG\",9807]],PARAMETER[\"Latitude of natural ori"
                    + "gin\",-17,ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8801]],PARAMETER[\"Longitud"
                    + "e of natural origin\",178.75,ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8802]],"
                    + "PARAMETER[\"Scale factor at natural origin\",0.99985,SCALEUNIT[\"unity\",1],ID[\"EPSG\",88"
                    + "05]],PARAMETER[\"False easting\",2000000,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8806]],PARAME"
                    + "TER[\"False northing\",4000000,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8807]]],CS[Cartesian,2]"
                    + ",AXIS[\"(E)\",east,ORDER[1],LENGTHUNIT[\"metre\",1]],AXIS[\"(N)\",north,ORDER[2],LENGTHUNI"
                    + "T[\"metre\",1]],USAGE[SCOPE[\"Cadastre, engineering survey, topographic mapping.\"],AREA"
                    + "[\"Fiji - onshore. Includes Viti Levu, Vanua Levu, Taveuni, the Yasawa Group, the Kad"
                    + "avu Group, the Lau Islands and Rotuma Islands.\"],BBOX[-20.81,176.81,-12.42,-178.15]]"
                    + ",ID[\"EPSG\",3460]]",
                178.0, -17.8,
                1920476.000231, 3911311.061643,
                1e-2, 1e-6);
    }

    /** LUREF to WGS 84 (4): a CRS that shares its datum with an IGNF CRS. */
    @Test
    void lurefLuxembourgTm() {
        assertPoint(
                "PROJCRS[\"LUREF / Luxembourg TM\",BASEGEOGCRS[\"LUREF\",DATUM[\"Luxembourg Reference Fram"
                    + "e\",ELLIPSOID[\"International 1924\",6378388,297,LENGTHUNIT[\"metre\",1]]],PRIMEM[\"Greenw"
                    + "ich\",0,ANGLEUNIT[\"degree\",0.0174532925199433]],ID[\"EPSG\",4181]],CONVERSION[\"Luxembou"
                    + "rg TM\",METHOD[\"Transverse Mercator\",ID[\"EPSG\",9807]],PARAMETER[\"Latitude of natural "
                    + "origin\",49.8333333333333,ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8801]],PAR"
                    + "AMETER[\"Longitude of natural origin\",6.16666666666667,ANGLEUNIT[\"degree\",0.017453292"
                    + "5199433],ID[\"EPSG\",8802]],PARAMETER[\"Scale factor at natural origin\",1,SCALEUNIT[\"un"
                    + "ity\",1],ID[\"EPSG\",8805]],PARAMETER[\"False easting\",80000,LENGTHUNIT[\"metre\",1],ID[\"E"
                    + "PSG\",8806]],PARAMETER[\"False northing\",100000,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8807]]"
                    + "],CS[Cartesian,2],AXIS[\"northing (X)\",north,ORDER[1],LENGTHUNIT[\"metre\",1]],AXIS[\"ea"
                    + "sting (Y)\",east,ORDER[2],LENGTHUNIT[\"metre\",1]],USAGE[SCOPE[\"Engineering survey, top"
                    + "ographic mapping.\"],AREA[\"Luxembourg.\"],BBOX[49.44,5.73,50.19,6.53]],ID[\"EPSG\",2169]"
                    + "]",
                6.13, 49.61,
                77244.695505, 75041.870948,
                1e-2, 1e-6);
    }

    /** Makassar (Jakarta): a datum shift for a CRS with a non-Greenwich prime meridian. */
    @Test
    void makassarJakartaNeiez() {
        assertPoint(
                "PROJCRS[\"Makassar (Jakarta) / NEIEZ\",BASEGEOGCRS[\"Makassar (Jakarta)\",DATUM[\"Makassa"
                    + "r (Jakarta)\",ELLIPSOID[\"Bessel 1841\",6377397.155,299.1528128,LENGTHUNIT[\"metre\",1]]]"
                    + ",PRIMEM[\"Jakarta\",106.807719444444,ANGLEUNIT[\"degree\",0.0174532925199433]],ID[\"EPSG\""
                    + ",4804]],CONVERSION[\"Netherlands East Indies Equatorial Zone (Jkt)\",METHOD[\"Mercator "
                    + "(variant A)\",ID[\"EPSG\",9804]],PARAMETER[\"Latitude of natural origin\",0,ANGLEUNIT[\"de"
                    + "gree\",0.0174532925199433],ID[\"EPSG\",8801]],PARAMETER[\"Longitude of natural origin\",3"
                    + ".19228055555556,ANGLEUNIT[\"degree\",0.0174532925199433],ID[\"EPSG\",8802]],PARAMETER[\"S"
                    + "cale factor at natural origin\",0.997,SCALEUNIT[\"unity\",1],ID[\"EPSG\",8805]],PARAMETER"
                    + "[\"False easting\",3900000,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8806]],PARAMETER[\"False nor"
                    + "thing\",900000,LENGTHUNIT[\"metre\",1],ID[\"EPSG\",8807]]],CS[Cartesian,2],AXIS[\"easting "
                    + "(X)\",east,ORDER[1],LENGTHUNIT[\"metre\",1]],AXIS[\"northing (Y)\",north,ORDER[2],LENGTHU"
                    + "NIT[\"metre\",1]],USAGE[SCOPE[\"Geodesy.\"],AREA[\"Indonesia - south west Sulawesi.\"],BBO"
                    + "X[-6.54,118.71,-1.88,120.78]],ID[\"EPSG\",5331]]",
                119.5, -5.1,
                4953984.356620922, 336863.5349146544,
                1e-2, 1e-6);
    }

    private static void assertPoint(
            String code, double lon, double lat, double x, double y,
            double xyTolerance, double llTolerance) {
        Proj proj = Proj4.projection(code);

        Point forward = Proj4.transform(WGS84, proj, new Point(lon, lat));
        assertNotNull(forward, "forward");
        assertEquals(x, forward.x, xyTolerance, "x");
        assertEquals(y, forward.y, xyTolerance, "y");

        Point inverse = Proj4.transform(proj, WGS84, new Point(x, y));
        assertNotNull(inverse, "inverse");
        assertEquals(lon, inverse.x, llTolerance, "longitude");
        assertEquals(lat, inverse.y, llTolerance, "latitude");
    }
}
