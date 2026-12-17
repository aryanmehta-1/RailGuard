package util;

import exception.RailGuardException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import model.Admin;
import model.Booking;
import model.Passenger;
import model.Route;
import model.SeatInventory;
import model.Train;
import model.User;

/**
<<<<<<< Updated upstream
 * MySQL JDBC persistence helper (tables, REPLACE INTO mirroring, SELECT summaries, and transactional cancellation).
=======
 * Pure MySQL JDBC persistence layer using DriverManager, Statement, PreparedStatement, ResultSet, and transactions.
>>>>>>> Stashed changes
 */
public class DatabaseHelper {

    private static final String URL =
            "jdbc:mysql://localhost:3306/railguard?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true";
    private static final String USER = "root";
    private static final String PASS = "root";

    private DatabaseHelper() {}

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASS);
    }

    public static void initTables() throws RailGuardException {
        try (Connection con = getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS users (user_id VARCHAR(20) PRIMARY KEY, role VARCHAR(15), "
                    + "name VARCHAR(100), email VARCHAR(100), phone VARCHAR(15), password VARCHAR(100), "
                    + "age INT, gender VARCHAR(5), extra_field VARCHAR(50))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS routes (route_id VARCHAR(15) PRIMARY KEY, stops VARCHAR(300))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS trains (train_no VARCHAR(15) PRIMARY KEY, name VARCHAR(100), "
                    + "route_id VARCHAR(15), departure_time VARCHAR(10), arrival_time VARCHAR(10), "
                    + "status VARCHAR(15), class_configs VARCHAR(255))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS inventory (inv_key VARCHAR(40) PRIMARY KEY, train_no VARCHAR(15), "
                    + "journey_date VARCHAR(10), travel_class VARCHAR(10), coaches INT, seats_per_coach INT, "
                    + "rac_capacity INT, wl_capacity INT, seat_matrix VARCHAR(255))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS bookings (pnr VARCHAR(20) PRIMARY KEY, passenger_id VARCHAR(20), "
                    + "train_no VARCHAR(15), journey_date VARCHAR(10), travel_class VARCHAR(10), from_station VARCHAR(15), "
                    + "to_station VARCHAR(15), traveller_name VARCHAR(100), age INT, gender VARCHAR(5), berth_pref VARCHAR(10), "
                    + "status VARCHAR(15), coach VARCHAR(15), seat_no INT, berth_type VARCHAR(10), fare DOUBLE, "
                    + "fare_breakdown VARCHAR(150), booked_at BIGINT)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS refunds (refund_id VARCHAR(20) PRIMARY KEY, pnr VARCHAR(20), "
                    + "amount DOUBLE, refund_percent DOUBLE, reason VARCHAR(100))");
        } catch (SQLException e) {
            throw new RailGuardException("Database error: " + e.getMessage());
        }
    }

    public static List<User> loadUsers() throws RailGuardException {
        List<User> list = new ArrayList<>();
        try (Connection con = getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM users")) {
            while (rs.next()) {
                String role = rs.getString("role");
                if (User.ROLE_ADMIN.equals(role)) {
                    list.add(new Admin(rs.getString("user_id"), rs.getString("name"), rs.getString("email"),
                            rs.getString("phone"), rs.getString("password"), rs.getInt("age"),
                            rs.getString("gender"), rs.getString("extra_field")));
                } else {
                    list.add(new Passenger(rs.getString("user_id"), rs.getString("name"), rs.getString("email"),
                            rs.getString("phone"), rs.getString("password"), rs.getInt("age"),
                            rs.getString("gender"), rs.getString("extra_field")));
                }
            }
        } catch (SQLException e) { throw new RailGuardException("Failed to load users: " + e.getMessage()); }
        return list;
    }

    public static void saveUser(User u) throws RailGuardException {
        String sql = "REPLACE INTO users VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, u.getUserId());
            ps.setString(2, u.getRole());
            ps.setString(3, u.getName());
            ps.setString(4, u.getEmail());
            ps.setString(5, u.getPhone());
            ps.setString(6, u.getCredential());
            ps.setInt(7, u.getAge());
            ps.setString(8, u.getGender());
            ps.setString(9, u.getExtraField());
            ps.executeUpdate();
        } catch (SQLException e) { throw new RailGuardException("Failed to save user: " + e.getMessage()); }
    }

    public static List<Route> loadRoutes() throws RailGuardException {
        List<Route> list = new ArrayList<>();
        try (Connection con = getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM routes")) {
            while (rs.next()) list.add(Route.parse(rs.getString("route_id"), rs.getString("stops")));
        } catch (SQLException e) { throw new RailGuardException("Failed to load routes: " + e.getMessage()); }
        return list;
    }

    public static void saveRoute(Route r) throws RailGuardException {
        String sql = "REPLACE INTO routes VALUES (?, ?)";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, r.getRouteId());
            ps.setString(2, r.serializeStops());
            ps.executeUpdate();
        } catch (SQLException e) { throw new RailGuardException("Failed to save route: " + e.getMessage()); }
    }

    public static List<Train> loadTrains() throws RailGuardException {
        List<Train> list = new ArrayList<>();
        try (Connection con = getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM trains")) {
            while (rs.next()) {
                list.add(new Train(rs.getString("train_no"), rs.getString("name"), rs.getString("route_id"),
                        rs.getString("departure_time"), rs.getString("arrival_time"),
                        rs.getString("status"), Train.parseConfigs(rs.getString("class_configs"))));
            }
        } catch (SQLException e) { throw new RailGuardException("Failed to load trains: " + e.getMessage()); }
        return list;
    }

    public static void saveTrain(Train t) throws RailGuardException {
        String sql = "REPLACE INTO trains VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, t.getTrainNo());
            ps.setString(2, t.getName());
            ps.setString(3, t.getRouteId());
            ps.setString(4, t.getDepartureTime());
            ps.setString(5, t.getArrivalTime());
            ps.setString(6, t.getStatus());
            ps.setString(7, t.serializeConfigs());
            ps.executeUpdate();
        } catch (SQLException e) { throw new RailGuardException("Failed to save train: " + e.getMessage()); }
    }

    public static List<SeatInventory> loadInventories() throws RailGuardException {
        List<SeatInventory> list = new ArrayList<>();
        try (Connection con = getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM inventory")) {
            while (rs.next()) {
                SeatInventory inv = new SeatInventory(rs.getString("train_no"), rs.getString("journey_date"),
                        rs.getString("travel_class"), rs.getInt("coaches"), rs.getInt("seats_per_coach"),
                        rs.getInt("rac_capacity"), rs.getInt("wl_capacity"));
                inv.decodeMatrix(rs.getString("seat_matrix"));
                list.add(inv);
            }
        } catch (SQLException e) { throw new RailGuardException("Failed to load inventory: " + e.getMessage()); }
        return list;
    }

    public static void saveInventory(SeatInventory inv) throws RailGuardException {
        String sql = "REPLACE INTO inventory VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, inv.getKey());
            ps.setString(2, inv.getTrainNo());
            ps.setString(3, inv.getJourneyDate());
            ps.setString(4, inv.getTravelClass());
            ps.setInt(5, inv.getCoaches());
            ps.setInt(6, inv.getSeatsPerCoach());
            ps.setInt(7, inv.getRacCapacity());
            ps.setInt(8, inv.getWlCapacity());
            ps.setString(9, inv.encodeMatrix());
            ps.executeUpdate();
        } catch (SQLException e) { throw new RailGuardException("Failed to save inventory: " + e.getMessage()); }
    }

    public static List<Booking> loadBookings() throws RailGuardException {
        List<Booking> list = new ArrayList<>();
        try (Connection con = getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM bookings")) {
            while (rs.next()) {
                list.add(new Booking(
                        rs.getString("pnr"), rs.getString("passenger_id"), rs.getString("train_no"),
                        rs.getString("journey_date"), rs.getString("travel_class"),
                        rs.getString("from_station"), rs.getString("to_station"),
                        rs.getString("traveller_name"), rs.getInt("age"), rs.getString("gender"),
                        rs.getString("berth_pref"), rs.getString("status"), rs.getString("coach"),
                        rs.getInt("seat_no"), rs.getString("berth_type"), rs.getDouble("fare"),
                        rs.getString("fare_breakdown"), rs.getLong("booked_at")));
            }
        } catch (SQLException e) { throw new RailGuardException("Failed to load bookings: " + e.getMessage()); }
        return list;
    }

    public static void saveBooking(Booking b) throws RailGuardException {
        String sql = "REPLACE INTO bookings VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, b.getPnr());
            ps.setString(2, b.getPassengerId());
            ps.setString(3, b.getTrainNo());
            ps.setString(4, b.getJourneyDate());
            ps.setString(5, b.getTravelClass());
            ps.setString(6, b.getFromStation());
            ps.setString(7, b.getToStation());
            ps.setString(8, b.getTravellerName());
            ps.setInt(9, b.getAge());
            ps.setString(10, b.getGender());
            ps.setString(11, b.getBerthPreference());
            ps.setString(12, b.getStatus());
            ps.setString(13, b.getCoach());
            ps.setInt(14, b.getSeatNumber());
            ps.setString(15, b.getBerthType());
            ps.setDouble(16, b.getFare());
            ps.setString(17, b.getFareBreakdown());
            ps.setLong(18, b.getBookedAt());
            ps.executeUpdate();
        } catch (SQLException e) { throw new RailGuardException("Failed to save booking: " + e.getMessage()); }
    }

    public static List<String[]> loadRefunds() throws RailGuardException {
        List<String[]> list = new ArrayList<>();
        try (Connection con = getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM refunds")) {
            while (rs.next()) {
                list.add(new String[] {
                    rs.getString("refund_id"), rs.getString("pnr"),
                    String.format("%.2f", rs.getDouble("amount")),
                    String.format("%.1f", rs.getDouble("refund_percent")),
                    rs.getString("reason")
                });
            }
        } catch (SQLException e) { throw new RailGuardException("Failed to load refunds: " + e.getMessage()); }
        return list;
    }

    // Transaction: booking update and refund insert succeed together or roll back together
    public static void cancelBookingWithTransaction(Booking b, String refundId, double amt, double pct, String reason)
            throws RailGuardException {
        String updateSql = "UPDATE bookings SET status = ?, coach = '', seat_no = 0, berth_type = '' WHERE pnr = ?";
        String refundSql = "REPLACE INTO refunds VALUES (?, ?, ?, ?, ?)";
        try (Connection con = getConnection()) {
            con.setAutoCommit(false);
            try (PreparedStatement ps1 = con.prepareStatement(updateSql);
                 PreparedStatement ps2 = con.prepareStatement(refundSql)) {
                ps1.setString(1, b.getStatus());
                ps1.setString(2, b.getPnr());
                ps1.executeUpdate();

                ps2.setString(1, refundId);
                ps2.setString(2, b.getPnr());
                ps2.setDouble(3, amt);
                ps2.setDouble(4, pct);
                ps2.setString(5, reason);
                ps2.executeUpdate();

                con.commit();
            } catch (SQLException ex) {
                con.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            throw new RailGuardException("Cancellation transaction failed: " + e.getMessage());
        }
    }

    public static void showDatabaseSummary() throws RailGuardException {
        try (Connection con = getConnection(); Statement st = con.createStatement()) {
            DatabaseMetaData meta = con.getMetaData();
            System.out.println("\n--- JDBC DATABASE STATUS ---");
            System.out.println(" DB Product : " + meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion());
            System.out.println(" JDBC Driver: " + meta.getDriverName());

            for (String table : new String[] { "users", "routes", "trains", "inventory", "bookings", "refunds" }) {
                try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table)) {
                    if (rs.next()) System.out.printf(" Table %-10s : %d row(s)%n", table, rs.getInt(1));
                }
            }

            System.out.println("\n Recent Bookings (via JDBC SELECT):");
            try (ResultSet rs = st.executeQuery("SELECT pnr, train_no, status, coach, seat_no, fare FROM bookings")) {
                while (rs.next()) {
                    int seatNo = rs.getInt("seat_no");
                    String seat = (seatNo > 0) ? (rs.getString("coach") + "-" + seatNo) : "-";
                    System.out.printf("  %s | Train %s | %-9s | Seat %-7s | Rs. %.2f%n",
                            rs.getString("pnr"), rs.getString("train_no"), rs.getString("status"),
                            seat, rs.getDouble("fare"));
                }
            }
        } catch (SQLException e) {
            throw new RailGuardException("Database error: " + e.getMessage());
        }
    }
}
