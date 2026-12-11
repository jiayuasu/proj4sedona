package org.datasyslab.proj4sedona.transform;

import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.core.Proj;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The per-point cost of a transform must not depend on how the projection name is
 * spelled. A name read from WKT has capitals ("Transverse Mercator"), and a check that
 * lower-cases it for every coordinate allocates a string per point: 64 bytes each,
 * 64 MB per million points of an ordinary 2D reprojection.
 */
class TransformAllocationTest {

    private static final int POINTS = 50_000;
    private static final String PARAMETERS =
        " +lat_0=0 +lon_0=9 +k=0.9996 +x_0=500000 +y_0=0 +ellps=GRS80 +units=m +no_defs";

    @Test
    void capitalsInTheProjectionNameDoNotAllocatePerPoint() {
        com.sun.management.ThreadMXBean threads = allocationCountingThreads();
        Proj wgs84 = Proj4.projection("WGS84");
        // The same projection under the two spellings; only the stored name differs
        Proj lowerCase = Proj4.projection("+proj=tmerc" + PARAMETERS);
        Proj capitals = Proj4.projection("+proj=Transverse_Mercator" + PARAMETERS);

        // Let the JIT settle on both before measuring either
        for (int round = 0; round < 3; round++) {
            allocatedPerPoint(threads, lowerCase, wgs84);
            allocatedPerPoint(threads, capitals, wgs84);
        }
        double lowerCaseBytes = Double.MAX_VALUE;
        double capitalsBytes = Double.MAX_VALUE;
        for (int round = 0; round < 3; round++) {
            lowerCaseBytes = Math.min(lowerCaseBytes, allocatedPerPoint(threads, lowerCase, wgs84));
            capitalsBytes = Math.min(capitalsBytes, allocatedPerPoint(threads, capitals, wgs84));
        }

        assertEquals(lowerCaseBytes, capitalsBytes, 8.0,
            "bytes allocated per point for +proj=Transverse_Mercator against +proj=tmerc");
    }

    @Test
    void recognisesTheGeocentricNamesInAnyCase() {
        for (String name : new String[] {"geocent", "geocentric", "Geocent", "GEOCENTRIC"}) {
            assertTrue(Transform.isGeocentName(name), name);
        }
        for (String name : new String[] {null, "", "longlat", "Transverse Mercator", "geocentr"}) {
            assertFalse(Transform.isGeocentName(name), String.valueOf(name));
        }
    }

    private static double allocatedPerPoint(
            com.sun.management.ThreadMXBean threads, Proj from, Proj to) {
        long thread = Thread.currentThread().getId();
        double checksum = 0;
        long before = threads.getThreadAllocatedBytes(thread);
        for (int i = 0; i < POINTS; i++) {
            Point result = Proj4.transform(from, to, new Point(500000 + (i % 1000), 5900000 + (i % 777)));
            checksum += result.x;
        }
        long after = threads.getThreadAllocatedBytes(thread);
        assumeTrue(checksum != 0);
        return (after - before) / (double) POINTS;
    }

    private static com.sun.management.ThreadMXBean allocationCountingThreads() {
        java.lang.management.ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        assumeTrue(bean instanceof com.sun.management.ThreadMXBean,
            "the JVM does not count allocated bytes per thread");
        com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) bean;
        assumeTrue(threads.isThreadAllocatedMemorySupported()
            && threads.isThreadAllocatedMemoryEnabled(),
            "the JVM does not count allocated bytes per thread");
        return threads;
    }
}
