## Changelog for v2.2.7

- Fix H2GIS-GRAALVM: add all the charsets to the native library, SHPREAD and DBFREAD failed on the DBF files without a .cpg file (read in cp1252, the default encoding)
- Fix set SRID on empty geometry
- Fix H2GIS-GRAALVM: write the changes at the commit (WRITE_DELAY 0), a process stopped just after a large commit (e.g. CREATE SPATIAL INDEX) could leave a corrupted database (Chunk 0 not found)
- Update to H2 2.6.260
- Fix DBFReader when the values are not valid. e.g. a file in cp1252 without code page nor .cpg file, read in UTF-8
