/**
 * H2GIS is a library that brings spatial support to the H2 Database Engine
 * <a href="http://www.h2database.com">http://www.h2database.com</a>. H2GIS is developed by CNRS
 * <a href="http://www.cnrs.fr/">http://www.cnrs.fr/</a>.
 *
 * This code is part of the H2GIS project. H2GIS is free software; 
 * you can redistribute it and/or modify it under the terms of the GNU
 * Lesser General Public License as published by the Free Software Foundation;
 * version 3.0 of the License.
 *
 * H2GIS is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public License
 * for more details <http://www.gnu.org/licenses/>.
 *
 *
 * For more information, please consult: <a href="http://www.h2gis.org/">http://www.h2gis.org/</a>
 * or contact directly: info_at_h2gis.org
 */

package org.h2gis.functions.io.dbf;

import org.h2.util.StringUtils;
import org.h2gis.api.DriverFunction;
import org.h2gis.api.EmptyProgressVisitor;
import org.h2gis.functions.factory.H2GISDBFactory;
import org.h2gis.functions.factory.H2GISFunctions;
import org.h2gis.functions.io.dbf.internal.DBFDriver;
import org.h2gis.functions.io.file_table.H2TableIndex;
import org.h2gis.functions.io.shp.SHPEngineTest;
import org.h2gis.postgis_jts.PostGISDBFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.File;
import java.io.IOException;
import java.sql.*;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Nicolas Fortin
 * @author Erwan Bocher, CNRS, 2020
 */
public class DBFImportExportTest {
    private static Connection connection;
    private static final String DB_NAME = "DBFImportExportTest";
    private static final Logger log = LoggerFactory.getLogger(DBFImportExportTest.class);
    private static final PostGISDBFactory dataSourceFactory = new PostGISDBFactory();

    @BeforeAll
    public static void tearUp() throws Exception {
        // Keep a connection alive to not close the DataBase on each unit test
        connection = H2GISDBFactory.createSpatialDataBase(DB_NAME);
        H2GISFunctions.registerFunction(connection.createStatement(), new DBFRead(), "");
        H2GISFunctions.registerFunction(connection.createStatement(), new DBFWrite(), "");
        H2GISFunctions.registerFunction(connection.createStatement(), new DBFTable(), "");
    }

    @AfterAll
    public static void tearDown() throws Exception {
        connection.close();
    }

    @Test
    public void exportTableTestGeomEnd() throws SQLException, IOException {
        Statement stat = connection.createStatement();
        File dbfFile = new File("target/area_export.dbf");
        stat.execute("DROP TABLE IF EXISTS AREA");
        stat.execute("create table area(idarea int primary key, val DOUBLE, descr CHAR(50))");
        stat.execute("insert into area values(1, 4.9406564584124654, 'main area')");
        stat.execute("insert into area values(2, 2.2250738585072009, 'second area')");
        // Create a dbf file using table area
        stat.execute("CALL DBFWrite('target/area_export.dbf', 'AREA', true)");
        // Read this dbf file to check values
        assertTrue(dbfFile.exists());
        DBFDriver dbfDriver = new DBFDriver();
        dbfDriver.initDriverFromFile(dbfFile);
        assertEquals(3, dbfDriver.getFieldCount());
        assertEquals(2, dbfDriver.getRowCount());
        assertEquals(1, dbfDriver.getField(0, 0).getInt());
        assertEquals(4.9406564584124654, dbfDriver.getField(0, 1).getDouble(), 1e-12);
        assertEquals("main area", dbfDriver.getField(0, 2).getString());
        assertEquals(2, dbfDriver.getField(1, 0).getInt());
        assertEquals(2.2250738585072009,  dbfDriver.getField(1, 1).getDouble(), 1e-12);
        assertEquals("second area", dbfDriver.getField(1,2).getString());
    }

    @Test
    public void importTableTestGeomEnd() throws SQLException, IOException {
        Statement st = connection.createStatement();
        final String path = SHPEngineTest.class.getResource("waternetwork.dbf").getPath();
        DriverFunction driver = new DBFDriverFunction();
        st.execute("DROP TABLE IF EXISTS waternetwork");
        driver.importFile(connection, "WATERNETWORK", new File(path), new EmptyProgressVisitor());
        // Query declared Table columns
        ResultSet rs = st.executeQuery("SELECT * FROM INFORMATION_SCHEMA.COLUMNS where TABLE_NAME = 'WATERNETWORK'");
        assertTrue(rs.next());
        assertEquals(H2TableIndex.PK_COLUMN_NAME,rs.getString("COLUMN_NAME"));
        assertEquals("INTEGER", rs.getString("DATA_TYPE"));
        assertTrue(rs.next());
        assertEquals("TYPE_AXE",rs.getString("COLUMN_NAME"));
        assertEquals("CHARACTER VARYING", rs.getString("DATA_TYPE"));
        assertEquals(254, rs.getInt("CHARACTER_MAXIMUM_LENGTH"));
        assertTrue(rs.next());
        assertEquals("GID",rs.getString("COLUMN_NAME"));
        assertEquals("BIGINT", rs.getString("DATA_TYPE"));
        assertTrue(rs.next());
        assertEquals("LENGTH",rs.getString("COLUMN_NAME"));
        assertEquals("DOUBLE PRECISION",rs.getString("DATA_TYPE"));
        rs.close();
        // Check content
        rs = st.executeQuery("SELECT * FROM WATERNETWORK");
        assertTrue(rs.next());
        assertEquals("river",rs.getString("type_axe"));
        assertEquals(9.492402903934545, rs.getDouble("length"), 1e-12);
        assertEquals(1, rs.getInt("GID"));
        assertTrue(rs.next());
        assertEquals("ditch", rs.getString("type_axe"));
        assertEquals(261.62989135452983, rs.getDouble("length"), 1e-12);
        assertEquals(2, rs.getInt("GID"));
        rs.close();
        // Computation
        rs = st.executeQuery("SELECT SUM(length) sumlen FROM WATERNETWORK");
        assertTrue(rs.next());
        assertEquals(28469.778049948833, rs.getDouble(1), 1e-12);
        rs.close();
        st.execute("drop table WATERNETWORK");
    }

    /**
     * A DBF file in cp1252 without code page in its header and without .cpg file
     * is read in UTF-8: the error says to set the encoding.
     */
    @Test
    public void readDBFWithoutEncodingTest() throws SQLException, IOException {
        Statement st = connection.createStatement();
        st.execute("DROP TABLE IF EXISTS CITIES, CITIES_UTF8, CITIES_CP1252");
        st.execute("CREATE TABLE CITIES(NAME VARCHAR); INSERT INTO CITIES VALUES ('Évreux'), ('Besançon')");
        File dbf = new File("target/cities_without_encoding.dbf");
        st.execute("CALL DBFWRITE('" + dbf.getPath() + "', 'CITIES', 'cp1252', true)");
        new File("target/cities_without_encoding.cpg").delete();
        // no code page in the header (byte 29)
        try (java.io.RandomAccessFile file = new java.io.RandomAccessFile(dbf, "rw")) {
            file.seek(29);
            file.write(0);
        }
        SQLException ex = assertThrows(SQLException.class, () ->
                st.execute("CALL DBFREAD('" + dbf.getPath() + "', 'CITIES_UTF8')"));
        assertTrue(ex.getMessage().contains("The value of the field NAME of the row 1 is not valid UTF-8"),
                ex.getMessage());
        st.execute("CALL DBFREAD('" + dbf.getPath() + "', 'CITIES_CP1252', 'cp1252')");
        try (ResultSet rs = st.executeQuery("SELECT NAME FROM CITIES_CP1252 ORDER BY NAME")) {
            assertTrue(rs.next());
            assertEquals("Besançon", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("Évreux", rs.getString(1));
            assertFalse(rs.next());
        }
        st.execute("DROP TABLE IF EXISTS CITIES, CITIES_UTF8, CITIES_CP1252");
    }

    /**
     * Read a DBF where the encoding is missing in header.
     */
    @Test
    public void readDBFRussianEncodingTest() throws SQLException {
        Statement st = connection.createStatement();
        st.execute("drop table if exists sotchi");
        st.execute("CALL DBFREAD("+ StringUtils.quoteStringSQL(DBFEngineTest.class.getResource("sotchi.dbf").getPath())+", 'SOTCHI', 'cp1251');");
        // Query declared Table columns
        ResultSet rs = st.executeQuery("SELECT * FROM sotchi");
        // Check if fields name are OK
        ResultSetMetaData meta = rs.getMetaData();
        assertEquals("B_ДНА",meta.getColumnName(5));
        assertEquals("ИМЕНА_УЧАС",meta.getColumnName(8));
        assertEquals("ДЛИНА_КАНА",meta.getColumnName(9));
        assertEquals("ДЛИНА_КАН_",meta.getColumnName(10));
        assertEquals("ИМЯ_МУООС",meta.getColumnName(11));
        assertTrue(rs.next());
        assertEquals("ВП-2", rs.getString("NAMESHEME"));
        assertEquals("Дубовский канал",rs.getString("NAME10000"));
        assertTrue(rs.next());
        assertEquals("ВП-2-кр1-2", rs.getString("NAMESHEME"));
        assertTrue(rs.next());
        assertEquals("ВП-1", rs.getString("NAMESHEME"));
        assertTrue(rs.next());
        assertEquals("ВП-2-кр1-4", rs.getString("NAMESHEME"));
        assertTrue(rs.next());
        assertEquals("ВП-2-кр1-4-8", rs.getString("NAMESHEME"));
        assertFalse(rs.next());
        rs.close();
        st.execute("drop table sotchi");
    }

    @Test
    public void testPkDuplicate() throws SQLException, IOException {
        Statement stat = connection.createStatement();
        File dbfFile = new File("target/area_export.dbf");
        stat.execute("DROP TABLE IF EXISTS AREA, AREA2");
        stat.execute("create table area("+H2TableIndex.PK_COLUMN_NAME+" INT, val DOUBLE, descr CHAR(50))");
        stat.execute("insert into area values(1, 4.9406564584124654, 'main area')");
        stat.execute("insert into area values(1, 2.2250738585072009, 'second area')");
        // Create a shape file using table area
        stat.execute("CALL DBFWrite('"+dbfFile.getPath()+"', 'AREA', true)");
        // Read this shape file to check values
        stat.execute("CALL DBFRead('"+dbfFile.getPath()+"', 'AREA2')");
        ResultSet rs = stat.executeQuery("SELECT * FROM AREA2");
        assertEquals(H2TableIndex.PK_COLUMN_NAME+"2", rs.getMetaData().getColumnName(1));
        assertEquals(H2TableIndex.PK_COLUMN_NAME, rs.getMetaData().getColumnName(2));
    }

    @Test
    public void testWriteDecimal() throws SQLException, IOException {
        Statement stat = connection.createStatement();
        File dbfFile = new File("target/area_export2.dbf");
        stat.execute("DROP TABLE IF EXISTS AREA, AREA2");
        stat.execute("create table area(id integer, val DECIMAL(13,3), descr CHAR(50))");
        double v1 = 40656458.41;
        double v2 = 25073858.50;
        stat.execute("insert into area values(1, "+v1+", 'main area')");
        stat.execute("insert into area values(2, "+v2+", 'second area')");
        // Create a shape file using table area
        stat.execute("CALL DBFWrite('"+dbfFile.getPath()+"', 'AREA', true)");
        // Read this shape file to check values
        stat.execute("CALL DBFRead('"+dbfFile.getPath()+"', 'AREA2')");
        ResultSet rs = stat.executeQuery("SELECT val FROM AREA2 order by id");
        assertTrue(rs.next());
        assertEquals(v1, rs.getDouble(1), 1e-12);
        assertTrue(rs.next());
        assertEquals(v2, rs.getDouble(1), 1e-12);
        assertFalse(rs.next());
        rs.close();
    }

    @Test
    public void testWriteReal() throws SQLException, IOException {
        Statement stat = connection.createStatement();
        File dbfFile = new File("target/area_export.dbf");
        stat.execute("DROP TABLE IF EXISTS AREA, AREA2");
        stat.execute("create table area(id integer, val REAL, descr CHAR(50))");
        double v1 = 406.56;
        double v2 = 250.73;
        stat.execute("insert into area values(1, "+v1+", 'main area')");
        stat.execute("insert into area values(2, "+v2+", 'second area')");
        // Create a shape file using table area
        stat.execute("CALL DBFWrite('"+dbfFile.getPath()+"', 'AREA', true)");
        // Read this shape file to check values
        stat.execute("CALL DBFRead('"+dbfFile.getPath()+"', 'AREA2')");
        ResultSet rs = stat.executeQuery("SELECT val FROM AREA2 order by id");
        assertTrue(rs.next());
        assertEquals(v1, rs.getDouble(1), 1e-2);
        assertTrue(rs.next());
        assertEquals(v2, rs.getDouble(1), 1e-2);
        assertFalse(rs.next());
        rs.close();
    }

    @Test
    public void testWriteReadEmptyTable1() throws SQLException {
        Statement stat = connection.createStatement();
        stat.execute("DROP TABLE IF EXISTS TABLE_EMPTY");
        stat.execute("DROP TABLE IF EXISTS TABLE_EMPTY_READ");
        stat.execute("create table TABLE_EMPTY(id INTEGER)");
        stat.execute("CALL DBFWrite('target/empty.dbf', 'TABLE_EMPTY', true);");
        stat.execute("CALL DBFRead('target/empty.dbf', 'TABLE_EMPTY_READ');");
        ResultSet res = stat.executeQuery("SELECT * FROM TABLE_EMPTY_READ;");
        ResultSetMetaData rsmd = res.getMetaData();
        assertTrue(rsmd.getColumnCount()==2);
        assertTrue(!res.next());
        stat.close();
    }

    @Test
    public void testWriteReadEmptyTable2() throws SQLException {
        Statement stat = connection.createStatement();
        stat.execute("DROP TABLE IF EXISTS TABLE_EMPTY");
        stat.execute("DROP TABLE IF EXISTS TABLE_EMPTY_READ");
        stat.execute("create table TABLE_EMPTY()");
        stat.execute("CALL DBFWrite('target/empty.dbf', 'TABLE_EMPTY', true);");
        stat.execute("CALL DBFRead('target/empty.dbf', 'TABLE_EMPTY_READ');");
        ResultSet res = stat.executeQuery("SELECT * FROM TABLE_EMPTY_READ;");
        ResultSetMetaData rsmd = res.getMetaData();
        assertTrue(rsmd.getColumnCount()==0);
        assertTrue(!res.next());
        stat.close();
    }

    @Test
    public void testWriteReadEmptyTablePOSTGIS(TestInfo testInfo) throws SQLException, IOException {
        String url = "jdbc:postgresql://localhost:5432/orbisgis_db";
        Properties props = new Properties();
        props.setProperty("user", "orbisgis");
        props.setProperty("password", "orbisgis");
        props.setProperty("url", url);
        Connection con = null;
        try {
            DataSource ds = dataSourceFactory.createDataSource(props);
            con = ds.getConnection();

        } catch (SQLException e) {
            log.warn("Cannot connect to the database to execute the test " + testInfo.getDisplayName());
        }
        if (con != null) {
            Statement stat = con.createStatement();
            stat.execute("DROP TABLE IF EXISTS dbf_postgis");
            stat.execute("create table dbf_postgis(idarea int primary key, val DOUBLE PRECISION, descr CHAR(50))");
            stat.execute("insert into dbf_postgis values(1, 4.9406564584124654, 'main area')");
            stat.execute("insert into dbf_postgis values(2, 2.2250738585072009, 'second area')");
            // Create a dbf file using table area
            DBFDriverFunction dbfDriverFunction =  new DBFDriverFunction();
            dbfDriverFunction.exportTable(con, "dbf_postgis", new File("target/area_export.dbf"), true, new EmptyProgressVisitor());
            dbfDriverFunction.importFile(con, "dbf_postgis_imported", new File("target/area_export.dbf"), true, new EmptyProgressVisitor());

            ResultSet res = stat.executeQuery("SELECT * FROM dbf_postgis_imported");
            assertTrue(res.next());
            assertEquals(1, res.getInt("idarea"));
            assertEquals(4.9406564584124654, res.getDouble("val"), 0.001);
            assertEquals("main area", res.getString("descr"));
            assertTrue(res.next());
            assertEquals(2, res.getInt("idarea"));
            assertEquals(2.2250738585072009, res.getDouble("val"), 0.001);
            assertEquals("second area", res.getString("descr"));
        }
    }

    @Test
    public void testWriteReadNotSensitive() throws SQLException, IOException {
        Statement stat = connection.createStatement();
        File dbfFile = new File("target/area_export.dbf");
        stat.execute("DROP TABLE IF EXISTS AREA, AREA2");
        stat.execute("create table area(id integer, val REAL, descr CHAR(50))");
        double v1 = 406.56;
        double v2 = 250.73;
        stat.execute("insert into area values(1, "+v1+", 'main area')");
        stat.execute("insert into area values(2, "+v2+", 'second area')");
        // Create a shape file using table area
        stat.execute("CALL DBFWrite('"+dbfFile.getPath()+"', 'area', true)");
        // Read this shape file to check values
        stat.execute("CALL DBFRead('"+dbfFile.getPath()+"', 'AREA2')");
        ResultSet rs = stat.executeQuery("SELECT val FROM AREA2 order by id");
        assertTrue(rs.next());
        assertEquals(v1, rs.getDouble(1), 1e-2);
        assertTrue(rs.next());
        assertEquals(v2, rs.getDouble(1), 1e-2);
        assertFalse(rs.next());
        rs.close();
    }
    /**
     * @return the number of rows of the query a that are not in b, and of b not in a
     */
    private static long[] except(Statement stat, String a, String b) throws SQLException {
        ResultSet res = stat.executeQuery("SELECT (SELECT COUNT(*) FROM (" + a + " EXCEPT " + b + ")), "
                + "(SELECT COUNT(*) FROM (" + b + " EXCEPT " + a + ")), (SELECT COUNT(*) FROM (" + a + ")), (SELECT COUNT(*) FROM (" + b + "))");
        assertTrue(res.next());
        long[] counts = {res.getLong(1), res.getLong(2), res.getLong(3), res.getLong(4)};
        res.close();
        return counts;
    }

    @Test
    public void testDBFTable() throws SQLException {
        try (Statement stat = connection.createStatement()) {
            String path = StringUtils.quoteStringSQL(DBFImportExportTest.class.getResource("null_values.dbf").getPath());
            stat.execute("CALL DBFRead(" + path + ", 'NULL_VALUES_IMPORTED', true)");
            long[] counts = except(stat, "SELECT OSM_ID, NAME, REF, TYPE, ONEWAY, BRIDGE, TUNNEL, MAXSPEED FROM NULL_VALUES_IMPORTED",
                    "SELECT * FROM DBFTable(" + path + ")");
            assertEquals(0, counts[0]);
            assertEquals(0, counts[1]);
            assertEquals(10, counts[3]);
            counts = except(stat, "SELECT NAME, OSM_ID FROM NULL_VALUES_IMPORTED", "SELECT * FROM DBFTable(" + path + ", 'name, OSM_ID')");
            assertEquals(0, counts[0]);
            assertEquals(0, counts[1]);
            stat.execute("DROP TABLE NULL_VALUES_IMPORTED");
            // encoding given by the file, or forced
            String encodingPath = StringUtils.quoteStringSQL(DBFImportExportTest.class.getResource("encoding_test.dbf").getPath());
            ResultSet res = stat.executeQuery("SELECT RIVERNAME FROM DBFTable(" + encodingPath + ", 'RIVERNAME') WHERE RIVERNAME = '松柏坑溪'");
            assertTrue(res.next());
            res.close();
            res = stat.executeQuery("SELECT COUNT(*) FROM DBFTable(" + encodingPath + ", 'RIVERNAME', 'ISO-8859-1') WHERE RIVERNAME = '松柏坑溪'");
            assertTrue(res.next());
            assertEquals(0, res.getLong(1));
            res.close();
            assertThrows(SQLException.class, () -> stat.executeQuery("SELECT * FROM DBFTable(" + path + ", 'NOPE')"));
            assertThrows(SQLException.class, () -> stat.executeQuery("SELECT * FROM DBFTable('target/does_not_exist.dbf')"));
        }
    }
}