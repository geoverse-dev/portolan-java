# Portolan Java

A lightweight Java implementation of the Portolan specification.

`portolan-java` provides JVM applications with a native API for reading, navigating, inspecting, and validating Portolan catalogs.

The library reads catalogs and authors Portolan 0.3.0 metadata in memory.
It returns storage-independent write plans that applications materialize.

The project is intended to make Portolan a **language-independent ecosystem**, rather than one whose reference implementation is implicitly tied to Python or to a particular CLI.

## Motivation

Portolan is a specification and interoperability contract.

Applications should not need to invoke a Python CLI, run a sidecar process, or independently reimplement the Portolan specification simply because they are written in Java.

A Java application should be able to use Portolan naturally:

```java
PortolanCatalog catalog =
    PortolanCatalog.open(URI.create("https://example.com/catalog.json"));

for (PortolanCollection collection : catalog.collections()) {
    System.out.println(collection.id());

    for (PortolanAsset asset : collection.assets()) {
        System.out.println(asset.href());
        System.out.println(asset.mediaType());
    }
}
```

This project provides that capability.

## STAC reader implementations

The normal API uses the lightweight reader bundled in `portolan-java`; it remains the default and
runs on Java 17:

```java
PortolanCatalog catalog = PortolanCatalog.open(path);
```

An optional provider delegates STAC discovery and loading to Parquetry:

```java
PortolanCatalog catalog =
    PortolanCatalog.open(path, StacReaderBackend.PARQUETRY);
```

The optional `dev.geoverse.portolan:portolan-java-parquetry` artifact must be present at runtime. It currently
requires Java 25 with preview features enabled because that is what the pinned Parquetry version
requires. Merely using the core does not introduce Parquetry or raise the Java 17 baseline. See
[Parquetry reader](docs/parquetry-reader.md) for setup, runtime, and compatibility details.

## Tolerant and strict reading

The original `open` API remains tolerant and unchanged. Applications that need diagnostics can use
`inspect`, while applications that want to reject catalogs with metadata or structural errors can
use `openStrict`:

```java
PortolanCatalog tolerant = PortolanCatalog.open(uri);

PortolanReadResult inspected = PortolanCatalog.inspect(uri);
for (PortolanFinding finding : inspected.findings()) {
    System.out.printf("%s %s: %s%n",
        finding.severity(), finding.requirement(), finding.message());
}

try {
    PortolanCatalog strict = PortolanCatalog.openStrict(uri);
} catch (PortolanValidationException invalid) {
    PortolanReadResult result = invalid.result();
}
```

Strict reading currently implements the supported metadata-only Portolan 0.2.0 and 0.3.0 profiles. It checks
JSON/STAC metadata, Portolan metadata, hierarchy, links, assets, providers, licenses, and bounding
boxes while traversing the catalog. The result explicitly exposes which scopes were checked and
which remain unchecked.

It does **not** inspect asset bytes or verify live hosting behavior. Those checks, and authoritative
full-catalog conformance, remain the responsibility of
[`rashid`](https://github.com/portolan-sdi/rashid). Therefore `strictlyValid()` means valid for the
documented Java strict-reading scope, not an unconditional Portolan compliance certification. See
[Strict reading](docs/strict-reading.md) for the complete contract.

Recursive discovery remains strict by default: a failed child read fails `collections()` or
`items()`. Applications that can use partial discovery can request entries and structured
diagnostics explicitly:

```java
PortolanTraversalResult<PortolanCollection> result = catalog.collectionsTolerant();
result.entries().forEach(collection -> System.out.println(collection.id()));
result.diagnostics().forEach(diagnostic ->
    System.out.printf("%s %s%n", diagnostic.code(), diagnostic.reference()));
```

`itemsTolerant()` provides the same behavior for recursive item discovery. Both methods stop at
cycles, preserve discovery order, and report `complete()` as false when a linked branch was omitted.

## Conformance checks

Install Java 17 and Maven.
Set `JAVA_HOME` to the Java 17 JDK.
Install the pinned `portolan-conformance` revision from the CI workflow.
Then run all supported profiles:

```bash
make check-conformance
```

Run one profile with `make check-conformance-read`, `make check-conformance-resource-resolution`,
`make check-conformance-compatibility`, `make check-conformance-metadata`, or
`make check-conformance-write`. `make check-conformance-all` also runs the traversal-resilience
profile. The project pins Portolan Conformance `v0.8.0`.

## Current scope

The expected API includes concepts such as:

```text
PortolanCatalog
PortolanCollection
PortolanItem
PortolanAsset
PortolanLink
PortolanAuthoring

CatalogReader
HrefResolver
Validator
ValidationResult
ConformanceChecker
```

Responsibilities include:

* reading Portolan/STAC structures;
* catalog traversal;
* collection discovery;
* item and asset discovery;
* HREF resolution;
* Portolan metadata;
* Portolan extensions;
* validation;
* conformance;
* specification version handling;
* typed representation of supported asset types.

## What this library does not do

`portolan-java` does not implement the underlying geospatial formats.

For example:

```text
Portolan catalog
      │
      ├── identifies GeoParquet asset
      │       └── GeoParquet implementation reads data
      │
      ├── identifies COG asset
      │       └── COG/GDAL/GeoTools implementation reads data
      │
      └── identifies other assets
              └── appropriate implementation handles data
```

Consequently, the core should not require large geospatial frameworks simply to understand a Portolan catalog.

## Relationship with `portolan-python`

`portolan-java` and `portolan-python` are sibling implementations:

```text
                    Portolan Specification
                      /             \
                     /               \
            portolan-python       portolan-java
                   │                   │
             Python ecosystem       JVM ecosystem
```

Neither implementation defines Portolan.

**The specification defines Portolan.**

Both libraries should share:

* conformance expectations;
* terminology;
* test fixtures where possible;
* canonical catalog examples;
* expected validation results;
* specification version behavior.

This allows cross-language tests such as:

```text
same catalog
    │
    ├── portolan-python → same semantic interpretation
    └── portolan-java   → same semantic interpretation
```

## Potential consumers

Examples include:

* GeoTools applications;
* JVM-based data pipelines;
* desktop GIS applications;
* Spark applications;
* catalog services;
* custom enterprise geospatial applications.

The external
[`geoserver-portolan`](https://github.com/geoverse-dev/geoserver-portolan)
plugin is one example of a consumer that uses this library.

## Package structure

A possible initial organization is:

```text
dev.geoverse.portolan
├── model
│   ├── PortolanCatalog
│   ├── PortolanCollection
│   ├── PortolanItem
│   ├── PortolanAsset
│   └── PortolanLink
├── io
│   └── CatalogReader
├── validation
│   ├── Validator
│   └── ValidationResult
├── conformance
│   └── ConformanceChecker
└── href
    └── HrefResolver
```

The actual package structure should remain deliberately small.

## Next steps

The authoring API creates and edits catalog graphs without storage access.
It implements SDK Write Profile v1.3. The planner requires caller-managed
`README.md` and `AGENTS.md` files beside every catalog and collection.
It also requires their canonical relations and `text/markdown` media type.
Deletion planning requires explicit previously managed metadata keys.
Storage materialization remains application-owned.

## Design principles

1. Portolan specification is the source of truth.
2. Native Java API with no Python runtime dependency.
3. No application-server dependency.
4. No geospatial framework dependency unless eventually justified by an optional module.
5. No implementation of GeoParquet, COG, PMTiles, etc. in core.
6. Small dependency graph.
7. Stable API suitable for embedding.
8. Cross-language semantic compatibility with `portolan-python`.

The long-term objective is simple:

> A Java developer should be able to support Portolan by adding a normal Java dependency.

## Local documentation

- [Scope](docs/scope.md) defines what belongs in the Java core.
- [Authoring](docs/authoring.md) describes graphs and storage-independent write plans.
- [Examples](docs/examples.md) shows basic API usage.
- [Development](docs/development.md) lists Maven and Make targets.
- [Distribution](docs/distribution.md) explains releases and Maven repositories.
- [Parquetry reader](docs/parquetry-reader.md) explains the optional STAC backend.
- [Strict reading](docs/strict-reading.md) documents inspection, strict mode, and its validation scope.

---
