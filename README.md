# Proj4Sedona

A high-performance Java library for coordinate system transformations, ported from Proj4js (https://github.com/proj4js/proj4js).

## Overview

Proj4Sedona provides coordinate system transformations, datum conversions, and projection operations for geospatial applications.

**Key Features:**
- High-performance: faster than Python's pyproj
- Format support: PROJ strings, WKT1/WKT2, PROJJSON, EPSG codes
- 34 map projections (Mercator, UTM, Lambert, Albers, Krovak, Oblique Mercator, Equal Earth, Geocentric, etc.), plus the longlat identity transform
- MGRS coordinate conversion
- GeoTIFF datum grids with PROJ CDN integration
- JTS geometry transformation support
- Extensive unit tests

## Documentation

Full documentation is available in the [docs/](docs/) folder:

- [Getting Started](docs/getting-started.md) -- installation and first transformation
- [Coordinate Transformations](docs/coordinate-transformations.md) -- single, batch, and flat array transforms
- [CRS Formats](docs/crs-formats.md) -- PROJ strings, WKT1, WKT2, PROJJSON, EPSG codes
- [Projections](docs/projections.md) -- all 34 map projections plus the longlat identity
- [Datum Transformations](docs/datum-transformations.md) -- 3-param, 7-param, and grid-based shifts
- [Grid Shifts](docs/grid-shifts.md) -- NTv2/GeoTIFF grid loading and CDN auto-fetching
- [MGRS Coordinates](docs/mgrs.md) -- Military Grid Reference System conversion
- [JTS Integration](docs/jts-integration.md) -- transforming JTS geometries
- [CRS Registry](docs/crs-registry.md) -- extending the CRS provider chain
- [Caching and Performance](docs/caching-and-performance.md) -- projection caching and thread safety
- [Constants Reference](docs/constants-reference.md) -- datums, ellipsoids, units, prime meridians

**Serialization compatibility:** Standard WKT/PROJJSON exporters now throw
`UnsupportedOperationException` instead of returning lossy output for definitions they
cannot represent. WKT2 and PROJJSON preserve supported three- and seven-parameter
`+towgs84` operations as a `BoundCRS` (geocentric sources are supported in PROJJSON
only), while WKT1 uses `TOWGS84`. Canonical named grid-shift datums such as NAD27
export through their standard datum identity; custom grid operations remain rejected.
All standard exporters reject `+over`, `+R_A`, and two-point `omerc`. WKT2 and
PROJJSON also reject `+approx`; WKT1 preserves approximate Transverse Mercator with
the executable `Fast_Transverse_Mercator` method. Use `toProjString()` for remaining
unsupported operation semantics. The complete list is in the
[CRS export fidelity guide](docs/crs-formats.md#export-fidelity).

## Quick Start

### Maven Dependency


### Basic Usage

```java
import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Point;
import org.datasyslab.proj4sedona.transform.Converter;

// Simple coordinate transformation
double[] result = Proj4.proj4(
    "+proj=longlat +datum=WGS84",
    "+proj=merc +datum=WGS84",
    new double[]{-77.0369, 38.9072}
);

// Using Point objects
Point p = Proj4.proj4("+proj=utm +zone=18 +datum=WGS84", new Point(-77.0, 38.9));

// Create a reusable converter
Converter conv = Proj4.proj4("EPSG:4326", "EPSG:3857");
Point result1 = conv.forward(new Point(-77.0, 38.9));
Point result2 = conv.inverse(result1);  // back to lon/lat
```

### High-Performance Batch Transformations

For transforming many coordinates efficiently:

```java
// Batch transformation (array of [x, y] pairs)
double[][] coords = {{-77.0, 38.9}, {-122.4, 37.8}, {0.0, 51.5}};
double[][] results = Proj4.transformBatch(
    "+proj=longlat +datum=WGS84",
    "+proj=merc +datum=WGS84",
    coords
);

// Flat array transformation [x1, y1, x2, y2, ...]
double[] flat = {-77.0, 38.9, -122.4, 37.8, 0.0, 51.5};
double[] flatResults = Proj4.transformFlat(
    "+proj=longlat +datum=WGS84",
    "+proj=merc +datum=WGS84",
    flat
);

// Use cached converter for repeated transformations
Converter conv = Proj4.cachedConverter("EPSG:4326", "EPSG:3857");
```

### Reusing a coordinate

Use the in-place API when processing a stream of points. The caller owns the mutable
`Point` and can reuse it for each vertex. Both methods return that same point on
success and preserve its measure. Check for a null result before reading the output.

```java
Converter utm = Proj4.cachedConverter("EPSG:4326", "EPSG:32618");
Point point = new Point(-74, 40.72, 75, 345);
if (utm.forwardInPlace(point) != null) {
    // point.x and point.y are now easting and northing in metres.
    utm.inverseInPlace(point);
}
```

For the built-in WGS 84, Web Mercator and WGS 84 UTM definitions, conversions
between geographic and projected coordinates allocate no temporary objects per
vertex. Other CRS pairs use the general transformation pipeline and may allocate
intermediate objects. Each thread needs its own point.

Inside a nominal UTM zone, the in-place methods use the traditional transverse
Mercator series. Over the final 0.01° they transition to the extended series,
which also handles points on and beyond the boundary. The regression tests
compare against the extended series within 0.00002 m forward and 2e-10° inverse.
Use `forward` and `inverse` to retain the original full-precision behavior
and leave the input point unchanged.

### Projection Caching

Avoid repeated parsing overhead with projection caching:

```java
import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.core.Proj;

// Preload common projections at startup (WGS84, Web Mercator, UTM zones 10-19)
Proj4.preloadCommonProjections();

// Or preload specific projections for your application
Proj4.preloadProjections(
    "+proj=utm +zone=32 +datum=WGS84",
    "+proj=lcc +lat_1=33 +lat_2=45 +datum=WGS84"
);

// Get or create cached projection
Proj proj = Proj4.getCachedProj("+proj=utm +zone=18 +datum=WGS84");

// Cache management
int size = Proj4.getCacheSize();  // Number of cached projections
Proj4.clearCache();               // Clear all cached projections
```

**When to use batch vs single transforms:**
- **Single transforms** (`proj4()` methods): For interactive use, < 10 points, or when working with Point objects
- **Batch transforms** (`transformBatch()`): For datasets with 100+ coordinates, ~30% faster than looping
- **Flat transforms** (`transformFlat()`): For coordinates in `[x1,y1,x2,y2,...]` format, most memory-efficient

### MGRS Coordinates

Convert between geographic coordinates and Military Grid Reference System (MGRS):

```java
import org.datasyslab.proj4sedona.Proj4;
import org.datasyslab.proj4sedona.mgrs.MGRS;

// Convert lon/lat to MGRS
String mgrs = Proj4.toMGRS(-77.0369, 38.9072);  // "18SUJ2338308450"

// With custom accuracy (0=100km, 1=10km, 2=1km, 3=100m, 4=10m, 5=1m)
String mgrs1km = Proj4.toMGRS(-77.0369, 38.9072, 2);  // "18SUJ2308"

// Convert MGRS to lon/lat
double[] lonLat = Proj4.fromMGRS("18SUJ2338308450");  // [-77.0369, 38.9072]

// Or use the MGRS class directly
String mgrs2 = MGRS.forward(new double[]{-77.0369, 38.9072}, 5);
double[] point = MGRS.toPoint("18SUJ2338308450");
double[] bbox = MGRS.inverse("18SUJ23");  // [left, bottom, right, top]
```

### Datum Transformations with Grid Shift Files

Proj4Sedona supports NAD grid shift transformations using NTv2 (.gsb) and GeoTIFF (.tif) files
from the PROJ CDN (https://cdn.proj.org/).

#### Manual Loading

```java
import org.datasyslab.proj4sedona.grid.GridLoader;
import org.datasyslab.proj4sedona.grid.GridData;

// Load a grid file from disk (format auto-detected)
GridLoader.loadFile("conus", "/path/to/us_noaa_conus.tif");

// Or load from byte array
byte[] gridData = Files.readAllBytes(Path.of("/path/to/grid.gsb"));
GridLoader.load("my_grid", gridData);

// Check if grid is loaded
if (GridLoader.has("conus")) {
    GridData grid = GridLoader.get("conus");
    System.out.println("Loaded " + grid.getSubgrids().size() + " subgrids");
}
```

#### Automatic CDN Fetching

Grid files can be automatically downloaded from the PROJ CDN when needed:

```java
import org.datasyslab.proj4sedona.grid.GridLoader;
import java.nio.file.Path;

// Enable auto-fetching from CDN
GridLoader.setAutoFetch(true);

// Optional: Set a cache directory for downloaded grids
GridLoader.setCacheDirectory(Path.of("/path/to/cache"));

// Now grids are fetched automatically when transformations need them
// For example, this will auto-download us_noaa_conus.tif if not already loaded:
List<NadgridInfo> grids = GridLoader.getNadgrids("@us_noaa_conus.tif,null");
```

#### Direct CDN Download

You can also fetch grids directly without enabling auto-fetch:

```java
import org.datasyslab.proj4sedona.grid.GridLoader;
import org.datasyslab.proj4sedona.grid.GridCdnFetcher;

// Fetch and load a specific grid
GridData grid = GridLoader.fetchFromCdn("us_noaa_conus.tif");

// Or fetch asynchronously
CompletableFuture<GridData> future = GridCdnFetcher.fetchAndLoadAsync("ca_nrc_ntv2_0.tif");
```

**Grid File Support:**
- **NTv2 (.gsb)**: Native support
- **GeoTIFF (.tif)**: Supported via `geotiff.java` (included as dependency)

**Common Grid Files:**
| Grid | Region | Use Case |
|------|--------|----------|
| `us_noaa_conus.tif` | US (CONUS) | NAD27 to NAD83 |
| `ca_nrc_ntv2_0.tif` | Canada | NAD27 to NAD83 |
| `us_noaa_alaska.tif` | Alaska | NAD27 to NAD83 |
| `us_noaa_hawaii.tif` | Hawaii | NAD27 to NAD83 |

## Supported Projections

34 map projections — the proj4js set except Laborde and Colombia Urban, which proj4js 2.23.0 added (see [Upstream Sync Status](#upstream-sync-status)) — plus the longlat identity transform. Identity is listed under Other below but is not counted among the 34:
- **Cylindrical**: Mercator, Transverse Mercator, UTM, Miller, Equirectangular, Cylindrical Equal Area, Cassini-Soldner, Swiss Oblique Mercator, Hotine Oblique Mercator, Gauss-Schreiber Transverse Mercator
- **Pseudocylindrical**: Sinusoidal, Mollweide, Robinson, Equal Earth, Eckert VI, Van der Grinten
- **Conic**: Lambert Conformal Conic, Albers Equal Area, Equidistant Conic, Polyconic, Krovak, Bonne
- **Azimuthal**: Lambert Azimuthal Equal Area, Stereographic, Oblique Stereographic Alternative, Azimuthal Equidistant, Orthographic, Gnomonic, Tilted Perspective
- **Other**: Geostationary Satellite, New Zealand Map Grid, Geocentric (ECEF), Quadrilateralized Spherical Cube, General Oblique Transformation (rotated pole), Identity (longlat)

## NetCDF CF Grid Mappings

`CfGridMapping` translates CF (Climate and Forecast) convention grid mapping attributes —
the parameter form used by netCDF files that carry no `crs_wkt` — into a PROJ string or
`Proj`, following CF conventions Appendix F:

```java
import org.datasyslab.proj4sedona.cf.CfGridMapping;

Map<String, Object> cf = new HashMap<>();
cf.put("grid_mapping_name", "lambert_conformal_conic");
cf.put("standard_parallel", new double[]{33.0, 45.0});
cf.put("longitude_of_central_meridian", -97.0);
cf.put("latitude_of_projection_origin", 40.0);

String projString = CfGridMapping.toProjString(cf);
// "+proj=lcc +lat_1=33 +lat_2=45 +lat_0=40 +lon_0=-97 +datum=WGS84 +no_defs"
Proj proj = CfGridMapping.toProj(cf);
String wkt = proj.toWkt2();
```

Supported grid mappings: `latitude_longitude`, `albers_conical_equal_area`,
`azimuthal_equidistant`, `geostationary`, `lambert_azimuthal_equal_area`,
`lambert_conformal_conic` (1SP/2SP), `lambert_cylindrical_equal_area`, `mercator`,
`orthographic`, `polar_stereographic`, `sinusoidal`, `stereographic`,
`transverse_mercator`, and netCDF-Java's `universal_transverse_mercator`. Ellipsoid and
datum attributes (`semi_major_axis`, `inverse_flattening`, `earth_radius`,
`reference_ellipsoid_name`, `horizontal_datum_name`, ...), prime meridians, `towgs84`,
and non-metre coordinate units (`toProjString(cf, "km")`) are handled; with no
identifying figure parameters, WGS 84 is assumed, as GDAL and pyproj do.

This module is a Proj4Sedona extension with no proj4js counterpart; its behavior is
validated against pyproj's `CRS.from_cf` and GDAL's `importFromCF1` (divergences between
those two are resolved case by case and documented in the Javadoc).

## Upstream Sync Status

Proj4Sedona tracks three upstream code bases. The port is complete and audited as of the
commits below — every upstream change up to these points is either ported, backported,
or documented as an intentional divergence (divergences follow PROJ where proj4js is
known to be wrong; each is noted in the relevant Javadoc and pinned by a test):

| Upstream | Ported through | Date |
|---|---|---|
| [proj4js](https://github.com/proj4js/proj4js) | commit `eeb627c`, except the projections listed below | 2026-12-08 |
| [wkt-parser](https://github.com/proj4js/wkt-parser) | v1.9.0 | 2026-11-12 |
| [mgrs](https://github.com/proj4js/mgrs) | v2.2.0 | 2026-07-21 |

The proj4js commit is newer than the published `proj4@2.23.0` npm package, so some
covered behavior may differ from that package until the next upstream release.

Five proj4js changes up to that commit add a projection or a variant of one and are not
ported yet:

| proj4js | Adds | Until it is ported |
|---|---|---|
| `d9b3d0c`, `4db3f2a` | Guam projection: `+proj=aeqd +guam`, method Guam Projection (EPSG:3993) | The method name is an unknown projection. In a PROJ string `+guam` is ignored and the plain Azimuthal Equidistant is used, up to 17 cm off on Guam. |
| `35ddac2`, `1fd16ee` | Laborde: `+proj=labrd`, Laborde Oblique Mercator (EPSG:8441, EPSG:29701) | Unknown projection. |
| `5ef2521`, `ba9071a` | Modified Krovak: `+proj=mod_krovak`, Krovak Modified and Krovak Modified (North Orientated) (EPSG:5515, EPSG:5516) | `mod_krovak` is an unknown projection. The two method names are read as the plain Krovak, about 3 cm off in each axis in Czechia. The false origin handling of these commits is ported. |
| `91140f3`, `d7fd394` | Transverse Mercator (South Orientated) and Lambert Conic Conformal (West Orientated) | Unknown projections. |
| `663a156`, `f3bc92d` | Colombia Urban: `+proj=col_urban`, `IGAC_Plano_Cartesiano` (EPSG:6244 to EPSG:6275) | Unknown projection. |

One of proj4js's own test points is deliberately not matched: `+proj=laea +R_A ...
+datum=NAD27` from WGS 84. proj4js applies no datum shift to NAD27 when its grids are
not loaded, and Proj4Sedona falls back to the registry's Helmert transformation for
EPSG:4267 instead (see
[Datum Transformations](docs/datum-transformations.md#grid-based-datum-shift)), which
moves that point's projected coordinates 8.3 m east and 2.5 m south.

The datum registry is synchronized as a complete snapshot of proj4js's generated
`lib/constants/Datum.js`, rather than inferred from the commit range above. The pinned
snapshot contains 493 canonical records and is guarded by an exhaustive count,
content-hash, field, and alias parity test. To verify or refresh it from a clean
proj4js checkout:

```bash
node scripts/sync-proj4js-datums.mjs --check /path/to/proj4js
# Omit --check to refresh the snapshot after intentionally advancing the pin.
```

To find upstream changes that may need porting since the last sync:

```bash
# In a proj4js checkout:
git log eeb627c..origin/main -- lib/

# For wkt-parser, diff the published packages:
npm pack wkt-parser@1.9.0 && npm pack wkt-parser@latest

# For MGRS, diff the published packages:
npm pack mgrs@2.2.0 && npm pack mgrs@latest
```

When updating this table, audit each new commit/diff hunk as ported, not applicable,
or needs-backport, and land backports one commit per upstream change.

## Building

```bash
mvn clean install
```

## Benchmarks

Run benchmarks against pyproj:

The strict `-Pbenchmarks` profile requires `python3` on `PATH` with the `pyproj` and
NumPy packages installed. The build intentionally fails when Python or either package
is missing, because the parity gate cannot validate results without its reference
implementation. The reference is pyproj 3.8.0 or later (PROJ 9.8), which needs Python
3.12 or later: older PROJ releases apply the spherical Equidistant Cylindrical formulas
on an ellipsoid, so the parity gate fails against them.

```bash
mvn verify -Pbenchmarks
```

This generates `target/benchmark_report.md` containing:
1. **Speedup vs pyproj**: Performance comparison table
2. **Correctness vs pyproj**: Error statistics (max/avg error per category)
3. **Parity coverage**: Every generated transform, grid, parser, serializer, and
   exhaustive active-EPSG meridian-axis case is reported as compared, explicitly
   skipped with a reason, or failed

The correctness pass is a build gate, not a best-effort benchmark. Missing or duplicate
reference rows, non-finite results, parse/serialization errors, stale skip or tolerance
declarations, and errors above tolerance all fail the Maven build after the report is
written.

**Benchmark Categories:**
- CRS initialization
- Single and batch transformations
- OSTN15 grid-based transformations

**Typical Results** (M1 MacBook Pro):
| Operation | Throughput |
|-----------|------------|
| Cached projection lookup | ~100M ops/sec |
| Single transformation | ~500K ops/sec |
| Batch 1000 points | ~2ms |

## Esri object names

Esri-style WKT (ArcGIS, the FileGDB API, Census TIGER/Line geodatabases) names datums
`D_<name>`, geographic systems `GCS_<name>`, and projected systems by Esri's own names such as
`NAD_1983_UTM_Zone_19N` or `NAD_1983_StatePlane_California_V_FIPS_0405_Feet`. Esri publishes the
contents of its projection engine database (Apache License 2.0), where every object carries its
WKID: the EPSG code wherever one exists, an Esri code otherwise. `scripts/sync-esri-aliases.py`
extracts an index of names to codes from a clone of that repository into
`src/main/resources/org/datasyslab/proj4sedona/constants/esri-aliases.tsv`, and `EsriAliases`
serves it.

The index carries no coordinate system parameters. When `CRSSerializer.toEpsgCode` meets an
Esri-named CRS, it resolves the definition behind the code through the ordinary providers
(bundled, cached, or fetched on demand from the remote catalog) and trusts the name only after
the parsed datum, ellipsoid, prime meridian, units, and projection parameters have been checked
against that definition. No geodetic parameter dataset is bundled with the library.

To regenerate after Esri publishes an update:

```bash
git clone https://github.com/Esri/projection-engine-db-doc.git .upstream/projection-engine-db-doc
python3 scripts/sync-esri-aliases.py .upstream/projection-engine-db-doc
python3 scripts/sync-esri-aliases.py --check .upstream/projection-engine-db-doc   # verify the committed index
```

The header of the generated file records the upstream commit it came from. See `NOTICE`.

## Releasing

To release a new version to Maven Central:

1. Update the version in `pom.xml`
2. Run `mvn clean deploy -DperformRelease -DskipTests`

## Use Cases

Proj4Sedona is suitable for a wide range of geospatial applications.
