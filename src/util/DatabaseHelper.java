package util;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collection;
import java.util.List;
import model.Booking;
import model.Train;
import model.User;

/**
 * MySQL JDBC persistence helper (tables, REPLACE INTO mirroring, SELECT summaries, and transactional cancellation).
 */
public class DatabaseHelper {

    private static final String DB_URL =
            "jdbc:mysql://localhost:3306/railguard?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true";
    private static final String DB_USER = "root";
    private static String dbPass = System.getenv("RAILGUARD_DB_PASS") != null
            ? System.getenv("RAILGUARD_DB_PASS") : "root";
    private static boolean connected = false;

    private DatabaseHelper() {}

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, dbPass);
    }

    public static void initDatabase(Collection<User> users, Collection<Train> trains,
                                    Collection<Booking> bookings, List<String[]> refunds) {
        try (Connection con = getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS users (user_id VARCHAR(20) PRIMARY KEY, "
                    + "role VARCHAR(15), name VARCHAR(100), email VARCHAR(100), phone VARCHAR(15), age INT, gender VARCHAR(5))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS trains (train_no VARCHAR(15) PRIMARY KEY, "
                    + "name VARCHAR(100), route_id VARCHAR(15), departure_time VARCHAR(10), arrival_time VARCHAR(10), status VARCHAR(15))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS bookings (pnr VARCHAR(20) PRIMARY KEY, passenger_id VARCHAR(20), "
                    + "train_no VARCHAR(15), journey_date VARCHAR(10), travel_class VARCHAR(10), status VARCHAR(15), "
                    + "coach VARCHAR(15), seat_no INT, fare DOUBLE)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS refunds (refund_id VARCHAR(20) PRIMARY KEY, "
                    + "pnr VARCHAR(20), amount DOUBLE, refund_percent DOUBLE, reason VARCHAR(100))");
            connected = true;
            for (User u : users) saveUser(u);
            for (Train t : trains) saveTrain(t);
            for (Booking b : bookings) saveBooking(b);
            for (String[] r : refunds) saveRefund(r[0], r[1], Double.parseDouble(r[3]), Double.parseDouble(r[4]), r[8]);
            System.out.println("[JDBC] Connected to MySQL database 'railguard'.");
        } catch (SQLException e) {
            connected = false;
            System.out.println("[JDBC] MySQL offline/credentials needed. Running in CSV mode.");
        }
    }

    public static void setPasswordAndRetry(String newPass, Collection<User> users,
                                           Collection<Train> trains, Collection<Booking> bookings,
                                           List<String[]> refunds) {
        dbPass = newPass;
        initDatabase(users, trains, bookings, refunds);
    }

    public static void saveUser(User u) {
        if (!connected) return;
        String sql = "REPLACE INTO users (user_id, role, name, email, phone, age, gender) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, u.getUserId()); ps.setString(2, u.getRole()); ps.setString(3, u.getName());
            ps.setString(4, u.getEmail()); ps.setString(5, u.getPhone()); ps.setInt(6, u.getAge());
            ps.setString(7, u.getGender());
            ps.executeUpdate();
        } catch (SQLException e) { System.out.println("[JDBC WARN] " + e.getMessage()); }
    }

    public static void saveTrain(Train t) {
        if (!connected) return;
        String sql = "REPLACE INTO trains (train_no, name, route_id, departure_time, arrival_time, status) VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, t.getTrainNo()); ps.setString(2, t.getName()); ps.setString(3, t.getRouteId());
            ps.setString(4, t.getDepartureTime()); ps.setString(5, t.getArrivalTime()); ps.setString(6, t.getStatus());
            ps.executeUpdate();
        } catch (SQLException e) { System.out.println("[JDBC WARN] " + e.getMessage()); }
    }

    public static void saveBooking(Booking b) {
        if (!connected) return;
        String sql = "REPLACE INTO bookings (pnr, passenger_id, train_no, journey_date, travel_class, status, coach, seat_no, fare) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, b.getPnr()); ps.setString(2, b.getPassengerId()); ps.setString(3, b.getTrainNo());
            ps.setString(4, b.getJourneyDate()); ps.setString(5, b.getTravelClass()); ps.setString(6, b.getStatus());
            ps.setString(7, b.getCoach()); ps.setInt(8, b.getSeatNumber()); ps.setDouble(9, b.getFare());
            ps.executeUpdate();
        } catch (SQLException e) { System.out.println("[JDBC WARN] " + e.getMessage()); }
    }

    private static void saveRefund(String refundId, String pnr, double amt, double pct, String reason) {
        String sql = "REPLACE INTO refunds (refund_id, pnr, amount, refund_percent, reason) VALUES (?, ?, ?, ?, ?)";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, refundId); ps.setString(2, pnr); ps.setDouble(3, amt);
            ps.setDouble(4, pct); ps.setString(5, reason);
            ps.executeUpdate();
        } catch (SQLException ignored) {}
    }

    public static void cancelBookingWithTransaction(Booking b, String refundId, double amt, double pct, String reason) {
        if (!connected) return;
        String updateSql = "UPDATE bookings SET status = ?, coach = '', seat_no = 0 WHERE pnr = ?";
        String refundSql = "REPLACE INTO refunds (refund_id, pnr, amount, refund_percent, reason) VALUES (?, ?, ?, ?, ?)";
        try (Connection con = getConnection()) {
            con.setAutoCommit(false);
            try (PreparedStatement ps1 = con.prepareStatement(updateSql);
                 PreparedStatement ps2 = con.prepareStatement(refundSql)) {
                ps1.setString(1, b.getStatus()); ps1.setString(2, b.getPnr());
                ps1.executeUpdate();
                ps2.setString(1, refundId); ps2.setString(2, b.getPnr()); ps2.setDouble(3, amt);
                ps2.setDouble(4, pct); ps2.setString(5, reason);
                ps2.executeUpdate();
                con.commit();
            } catch (SQLException ex) {
                con.rollback();
                throw ex;
            }
        } catch (SQLException e) { System.out.println("[JDBC WARN] Transaction rolled back: " + e.getMessage()); }
    }

    public static boolean isConnected() { return connected; }

    public static void showDatabaseSummary() {
        if (!connected) { System.out.println("[JDBC] Not connected to MySQL yet."); return; }
        try (Connection con = getConnection(); Statement st = con.createStatement()) {
            DatabaseMetaData meta = con.getMetaData();
            System.out.println("\n--- JDBC DATABASE STATUS ---");
            System.out.println(" DB Product : " + meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion());
            System.out.println(" JDBC Driver: " + meta.getDriverName());
            for (String table : new String[] { "users", "trains", "bookings", "refunds" }) {
                try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table)) {
                    if (rs.next()) System.out.printf(" Table %-10s : %d row(s)%n", table, rs.getInt(1));
                }
            }
            System.out.println("\n Recent Bookings (via JDBC SELECT):");
            try (ResultSet rs = st.executeQuery("SELECT pnr, train_no, status, coach, seat_no, fare FROM bookings")) {
                while (rs.next()) {
                    int seatNo = rs.getInt("seat_no");
                    String seat = seatNo > 0 ? rs.getString("coach") + "-" + seatNo : "-";
                    System.out.printf("  %s | Train %s | %-9s | Seat %-7s | Rs. %.2f%n",
                            rs.getString("pnr"), rs.getString("train_no"), rs.getString("status"),
                            seat, rs.getDouble("fare"));
                }
            }
        } catch (SQLException e) { System.out.println("[JDBC ERROR] " + e.getMessage()); }
    }
}