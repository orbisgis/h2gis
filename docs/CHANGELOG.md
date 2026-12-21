## Changelog for v2.2.7

- Fix H2GIS-GRAALVM: add all the charsets to the native library, SHPREAD and DBFREAD failed on the DBF files without a .cpg file (read in cp1252, the default encoding)
