import java.io.*;
import java.sql.*;
import java.util.*;
import javax.servlet.*;
import javax.servlet.http.*;

// ---------------- TICKET CLASS ----------------
class Ticket implements Serializable {
    private static final long serialVersionUID = 1L;

    String name, mobile, source, destination;
    int seat;

    Ticket(String name, String mobile, String source, String destination, int seat) {
        this.name = name;
        this.mobile = mobile;
        this.source = source;
        this.destination = destination;
        this.seat = seat;
    }
}

// ---------------- APPENDING OBJECT OUTPUT STREAM ----------------
class AppendingObjectOutputStream extends ObjectOutputStream {
    public AppendingObjectOutputStream(OutputStream out) throws IOException {
        super(out);
    }

    @Override
    protected void writeStreamHeader() throws IOException {
        reset();
    }
}

// ---------------- TICKET SYSTEM CLASS ----------------
class TicketSystem {

    private static int totalSeats = 10;
    private static final Object lock = new Object();
    private static List<Ticket> bookings = new ArrayList<>();

    private static final String TEXT_FILE   = "C:\\Users\\RANGANATHA M\\OnlineTicketBooking1\\bookings.txt";
    private static final String BINARY_FILE = "C:\\Users\\RANGANATHA M\\OnlineTicketBooking1\\ticket.dat";

    public static List<Ticket> getBookings() {
        return bookings;
    }

    // ---------------- DB CONNECTION ----------------
    public static Connection getConnection() throws Exception {
        Class.forName("com.mysql.cj.jdbc.Driver");
        Connection con = DriverManager.getConnection(
            "jdbc:mysql://localhost:3306/ticketdb?useSSL=false&serverTimezone=UTC",
            "root",
            "root"
        );
        System.out.println("DATABASE CONNECTED");
        return con;
    }

    // ---------------- BOOK ----------------
    public static String book(String name, String mobile, String source, String dest, int seat) {

        // Basic input validation
        if (name == null || name.trim().isEmpty() ||
            mobile == null || mobile.trim().isEmpty() ||
            source == null || source.trim().isEmpty() ||
            dest == null || dest.trim().isEmpty() ||
            seat <= 0) {
            return "INVALID INPUT";
        }

        synchronized (lock) {

            if (totalSeats <= 0) {
                return "NO SEATS AVAILABLE";
            }

            // CHECK 1 — Seat already booked
            for (Ticket t : bookings) {
                if (t.seat == seat) {
                    return "SEAT " + seat + " IS ALREADY BOOKED. Please choose a different seat.";
                }
            }

            // CHECK 2 — Person already has a booking
            for (Ticket t : bookings) {
                if (t.mobile.equals(mobile)) {
                    return "YOU ALREADY HAVE A BOOKING for Seat " + t.seat + ". Cancel it first to book again.";
                }
            }

            totalSeats--;

            Ticket t = new Ticket(name, mobile, source, dest, seat);

            try {
                // ---------------- TEXT FILE ----------------
                try (FileWriter fw = new FileWriter(TEXT_FILE, true)) {
                    fw.write(name + " | " + mobile + " | " + source + " -> " + dest + " | Seat:" + seat + "\n");
                }

                // ---------------- BINARY FILE ----------------
                File binFile = new File(BINARY_FILE);
                boolean fileExists = binFile.exists() && binFile.length() > 0;

                try (FileOutputStream fos = new FileOutputStream(binFile, true);
                     ObjectOutputStream oos = fileExists
                         ? new AppendingObjectOutputStream(fos)
                         : new ObjectOutputStream(fos)) {
                    oos.writeObject(t);
                }

                // ---------------- MYSQL INSERT ----------------
                try (Connection con = getConnection();
                     PreparedStatement ps = con.prepareStatement(
                         "INSERT INTO tickets(name, mobile, source, destination, seat) VALUES(?,?,?,?,?)")) {

                    ps.setString(1, name);
                    ps.setString(2, mobile);
                    ps.setString(3, source);
                    ps.setString(4, dest);
                    ps.setInt(5, seat);

                    int rows = ps.executeUpdate();
                    System.out.println("ROWS INSERTED = " + rows);
                }

                bookings.add(t);
                return "SUCCESS";

            } catch (Exception e) {
                totalSeats++; // Rollback seat count
                System.out.println("ERROR DURING BOOKING:");
                e.printStackTrace();
                return "BOOKING FAILED: " + e.getMessage();
            }
        }
    }

    // ---------------- CANCEL ----------------
    public static synchronized String cancel(String mobile, int seat) {

        Iterator<Ticket> it = bookings.iterator();

        while (it.hasNext()) {
            Ticket t = it.next();

            if (t.mobile.equals(mobile) && t.seat == seat) {
                it.remove();
                totalSeats++;

                // DELETE FROM DB
                try (Connection con = getConnection();
                     PreparedStatement ps = con.prepareStatement(
                         "DELETE FROM tickets WHERE mobile=? AND seat=?")) {

                    ps.setString(1, mobile);
                    ps.setInt(2, seat);
                    int rows = ps.executeUpdate();
                    System.out.println("ROWS DELETED = " + rows);

                } catch (Exception e) {
                    System.out.println("DB DELETE ERROR:");
                    e.printStackTrace();
                }

                return "TICKET CANCELLED SUCCESSFULLY";
            }
        }

        return "BOOKING NOT FOUND";
    }
}

// ---------------- SERVLET ----------------
public class BookingServlet extends HttpServlet {

    // XSS protection
    private String escape(String input) {
        if (input == null) return "";
        return input.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;");
    }

    protected void doPost(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {

        res.setContentType("text/html;charset=UTF-8");
        PrintWriter out = res.getWriter();

        String action = req.getParameter("action");

        if (action == null || action.isEmpty()) {
            out.println("<h3 style='color:red;'>ERROR: No action specified.</h3>");
            return;
        }

        try {

            // ================= BOOK =================
            if (action.equals("book")) {

                String name   = req.getParameter("name");
                String mobile = req.getParameter("mobile");
                String source = req.getParameter("source");
                String dest   = req.getParameter("destination");
                int seat      = Integer.parseInt(req.getParameter("seat"));

                System.out.println("BOOK REQUEST RECEIVED");

                String result = TicketSystem.book(name, mobile, source, dest, seat);
                boolean success = result.equals("SUCCESS");

                out.println("<html><head>");

                // Auto redirect back after 3 seconds on failure
                if (!success) {
                    out.println("<meta http-equiv='refresh' content='3;url=index.html'>");
                }

                out.println("<style>");
                out.println("body { font-family: Segoe UI; background: #eef2f7; text-align: center; margin: 0; padding: 0; }");
                out.println(".card { width: 450px; margin: 100px auto; background: white; padding: 35px;");
                out.println("border-radius: 14px; box-shadow: 0 10px 30px rgba(0,0,0,0.15); }");
                out.println("a { display:inline-block; margin-top:15px; padding:10px 25px;");
                out.println("background:#1f2a44; color:white; border-radius:8px; text-decoration:none; }");
                out.println("</style></head>");
                out.println("<body><div class='card'>");

                if (success) {
                    out.println("<h2 style='color:green;'>&#10003; Booking Confirmed!</h2>");
                    out.println("<p>Thank you, <b>" + escape(name) + "</b>!</p>");
                    out.println("<p><b>Mobile:</b> " + escape(mobile) + "</p>");
                    out.println("<p><b>Route:</b> " + escape(source) + " &rarr; " + escape(dest) + "</p>");
                    out.println("<p><b>Seat No:</b> " + seat + "</p>");
                    out.println("<a href='index.html'>Back to Home</a>");
                } else {
                    out.println("<h2 style='color:red;'>&#10008; Booking Failed</h2>");
                    out.println("<p style='color:darkorange; font-size:15px;'><b>" + escape(result) + "</b></p>");
                    out.println("<p style='color:gray;'>Redirecting back in 3 seconds...</p>");
                    out.println("<a href='index.html'>Go Back Now</a>");
                }

                out.println("</div></body></html>");
            }

            // ================= CANCEL =================
            else if (action.equals("cancel")) {

                String mobile = req.getParameter("mobile");
                int seat      = Integer.parseInt(req.getParameter("seat"));

                String msg = TicketSystem.cancel(mobile, seat);
                boolean success = msg.contains("SUCCESS");

                out.println("<html><head>");
                out.println("<style>");
                out.println("body { font-family: Segoe UI; background: #f5f7fa; text-align: center; }");
                out.println(".card { width: 400px; margin: 120px auto; background: white; padding: 30px;");
                out.println("border-radius: 14px; box-shadow: 0 10px 25px rgba(0,0,0,0.15); }");
                out.println("a { display:inline-block; margin-top:15px; padding:10px 25px;");
                out.println("background:#1f2a44; color:white; border-radius:8px; text-decoration:none; }");
                out.println("</style></head>");
                out.println("<body><div class='card'>");
                out.println("<h2 style='color:" + (success ? "green" : "red") + ";'>"
                          + (success ? "&#10003; " : "&#10008; ") + escape(msg) + "</h2>");
                out.println("<a href='index.html'>Back to Home</a>");
                out.println("</div></body></html>");
            }

            // ================= VIEW =================
            else if (action.equals("view")) {

                List<Ticket> list = TicketSystem.getBookings();

                out.println("<html><head>");
                out.println("<style>");
                out.println("body { font-family: Segoe UI; background: #f5f7fa; text-align: center; }");
                out.println("h2 { color: #1f2a44; }");
                out.println("table { margin: auto; width: 85%; border-collapse: collapse; background: white;");
                out.println("box-shadow: 0 5px 20px rgba(0,0,0,0.1); border-radius: 10px; overflow: hidden; }");
                out.println("th { background: #1f2a44; color: white; padding: 12px; }");
                out.println("td { padding: 10px; border-bottom: 1px solid #eee; }");
                out.println("tr:hover { background: #f0f4ff; }");
                out.println("a { display:inline-block; margin-top:20px; padding:10px 25px;");
                out.println("background:#1f2a44; color:white; border-radius:8px; text-decoration:none; }");
                out.println("</style></head>");
                out.println("<body>");
                out.println("<h2>Booked Tickets</h2>");

                if (list.isEmpty()) {
                    out.println("<p style='color:gray;'>No bookings found.</p>");
                } else {
                    out.println("<table>");
                    out.println("<tr>");
                    out.println("<th>#</th><th>Name</th><th>Mobile</th><th>Source</th><th>Destination</th><th>Seat</th>");
                    out.println("</tr>");

                    int count = 1;
                    for (Ticket t : list) {
                        out.println("<tr>");
                        out.println("<td>" + count++ + "</td>");
                        out.println("<td>" + escape(t.name)        + "</td>");
                        out.println("<td>" + escape(t.mobile)      + "</td>");
                        out.println("<td>" + escape(t.source)      + "</td>");
                        out.println("<td>" + escape(t.destination) + "</td>");
                        out.println("<td>" + t.seat                + "</td>");
                        out.println("</tr>");
                    }

                    out.println("</table>");
                }

                out.println("<a href='index.html'>Back to Home</a>");
                out.println("</body></html>");
            }

            // ================= UNKNOWN =================
            else {
                out.println("<h3 style='color:red;'>ERROR: Unknown action.</h3>");
            }

        } catch (NumberFormatException e) {
            out.println("<html><body style='text-align:center;font-family:Segoe UI;'>");
            out.println("<div style='width:400px;margin:120px auto;background:white;padding:30px;border-radius:12px;'>");
            out.println("<h3 style='color:red;'>ERROR: Invalid seat number entered.</h3>");
            out.println("<a href='index.html'>Go Back</a>");
            out.println("</div></body></html>");
        } catch (Exception e) {
            e.printStackTrace();
            out.println("<h3 style='color:red;'>ERROR: " + escape(e.getMessage()) + "</h3>");
        }
    }
}