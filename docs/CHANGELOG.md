## Changelog for v2.2.7

- Fix H2GIS-GRAALVM: add all the charsets to the native library, SHPREAD and DBFREAD failed on the DBF files in cp1252 and in the other encodings except UTF-8 and ISO-8859-1
- Fix set SRID on empty geometry
- Update to H2 2.6.260: fixes the databases corrupted (Chunk 0 not found) when the process stopped just after a large commit (e.g. CREATE SPATIAL INDEX), and the files that grew without limit after deletes with H2 2.5.x (compact them with SHUTDOWN COMPACT)
- Fix DBFREAD and SHPREAD: clear error message when the values of a DBF file are not valid in its encoding, e.g. a file in cp1252 without code page nor .cpg file, read in UTF-8
