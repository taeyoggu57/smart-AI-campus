package campus;

import java.sql.*;
import java.security.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.util.*;

public class Database {
    public static Connection open() throws Exception {
        Class.forName("org.sqlite.JDBC");
        Connection c = DriverManager.getConnection("jdbc:sqlite:campus_erp.db");
        try (Statement s = c.createStatement()) {
            s.execute("PRAGMA foreign_keys=ON");
            s.execute("PRAGMA busy_timeout=5000");
        }
        return c;
    }

    public static void init() throws Exception {
        try (Connection c=open(); Statement s=c.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS users(id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT UNIQUE NOT NULL, password_hash TEXT NOT NULL, salt TEXT NOT NULL, role TEXT NOT NULL, student_id TEXT, created_at TEXT DEFAULT CURRENT_TIMESTAMP)");
            s.execute("CREATE TABLE IF NOT EXISTS students(student_id TEXT PRIMARY KEY, name TEXT NOT NULL, department TEXT, year TEXT, email TEXT, phone TEXT, guardian TEXT)");
            s.execute("CREATE TABLE IF NOT EXISTS courses(id INTEGER PRIMARY KEY AUTOINCREMENT, code TEXT UNIQUE, title TEXT, faculty TEXT)");
            s.execute("CREATE TABLE IF NOT EXISTS class_schedule(id INTEGER PRIMARY KEY AUTOINCREMENT, course_code TEXT, day TEXT, start_time TEXT, end_time TEXT, room TEXT)");
            s.execute("CREATE UNIQUE INDEX IF NOT EXISTS one_student_login ON users(student_id) WHERE role='STUDENT'");
            s.execute("CREATE TABLE IF NOT EXISTS attendance(id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT, course_code TEXT, present INTEGER DEFAULT 0, total INTEGER DEFAULT 0, FOREIGN KEY(student_id) REFERENCES students(student_id))");
            s.execute("CREATE TABLE IF NOT EXISTS marks(id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT, course_code TEXT, internal_mark REAL DEFAULT 0, assignment_mark REAL DEFAULT 0, FOREIGN KEY(student_id) REFERENCES students(student_id))");
            s.execute("CREATE TABLE IF NOT EXISTS fees(id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT, semester TEXT, tuition REAL, lab REAL, library REAL, exam REAL, other REAL, paid REAL DEFAULT 0, due_date TEXT, FOREIGN KEY(student_id) REFERENCES students(student_id))");
            s.execute("CREATE TABLE IF NOT EXISTS complaints(id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT, subject TEXT, body TEXT, category TEXT, priority TEXT, status TEXT DEFAULT 'Submitted', created_at TEXT DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(student_id) REFERENCES students(student_id))");
            s.execute("CREATE TABLE IF NOT EXISTS leaves(id INTEGER PRIMARY KEY AUTOINCREMENT, student_id TEXT, from_date TEXT, to_date TEXT, reason TEXT, status TEXT DEFAULT 'Pending', created_at TEXT DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(student_id) REFERENCES students(student_id))");
            s.execute("CREATE TABLE IF NOT EXISTS notices(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, body TEXT, audience TEXT DEFAULT 'All', created_at TEXT DEFAULT CURRENT_TIMESTAMP)");
            s.execute("CREATE TABLE IF NOT EXISTS sessions(token TEXT PRIMARY KEY, user_id INTEGER, expires_at INTEGER, FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE)");
        }
        seed();
    }

    private static String hash(String password, String salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), Base64.getDecoder().decode(salt), 120000, 256);
        byte[] out = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        spec.clearPassword();
        return Base64.getEncoder().encodeToString(out);
    }
    public static String salt() {
        byte[] b=new byte[16]; new SecureRandom().nextBytes(b); return Base64.getEncoder().encodeToString(b);
    }
    public static void createUser(Connection c, String username, String password, String role, String studentId) throws Exception {
        String salt=salt(), h=hash(password,salt);
        try(PreparedStatement p=c.prepareStatement("INSERT INTO users(username,password_hash,salt,role,student_id) VALUES(?,?,?,?,?)")) {
            p.setString(1,username); p.setString(2,h); p.setString(3,salt); p.setString(4,role); p.setString(5,studentId); p.executeUpdate();
        }
    }
    public static boolean verify(String password, String salt, String expected) throws Exception {
        return MessageDigest.isEqual(hash(password,salt).getBytes(), expected.getBytes());
    }
    private static void seed() throws Exception {
        try(Connection c=open()) {
            try(Statement st=c.createStatement(); ResultSet rs=st.executeQuery("SELECT COUNT(*) FROM users")) {
                if(rs.next() && rs.getInt(1)>0) return;
            }
            c.setAutoCommit(false);
            createUser(c,"admin","Admin@12345","ADMIN",null);
            String[][] students={
                {"S001","Aarav Sharma","BCA","2nd Year","aarav@example.edu","9000000001","R. Sharma"},
                {"S002","Priya Verma","BCA","2nd Year","priya@example.edu","9000000002","S. Verma"},
                {"S003","Rohan Singh","BBA","1st Year","rohan@example.edu","9000000003","M. Singh"},
                {"S004","Ananya Gupta","BCA","3rd Year","ananya@example.edu","9000000004","P. Gupta"}
            };
            try(PreparedStatement p=c.prepareStatement("INSERT INTO students VALUES(?,?,?,?,?,?,?)")) {
                for(String[] a:students){for(int i=0;i<a.length;i++)p.setString(i+1,a[i]);p.addBatch();} p.executeBatch();
            }
            String[][] courses={{"BCA201","Java Programming","Dr. Mehta"},{"BCA202","Database Systems","Ms. Rao"},{"BCA203","Computer Networks","Mr. Khan"},{"BBA101","Business Communication","Ms. Das"}};
            try(PreparedStatement p=c.prepareStatement("INSERT INTO courses(code,title,faculty) VALUES(?,?,?)")) {
                for(String[] a:courses){for(int i=0;i<3;i++)p.setString(i+1,a[i]);p.addBatch();}p.executeBatch();
            }
            String[] ids={"S001","S002","S003","S004"};
            int[][] pres={{27,30,24,30,20,30},{19,30,22,30,25,30},{28,30,26,30,27,30},{15,30,18,30,21,30}};
            String[] cc={"BCA201","BCA202","BCA203"};
            for(int i=0;i<ids.length;i++){
                for(int j=0;j<3;j++){
                    try(PreparedStatement p=c.prepareStatement("INSERT INTO attendance(student_id,course_code,present,total) VALUES(?,?,?,?)")){
                        p.setString(1,ids[i]);p.setString(2,cc[j]);p.setInt(3,pres[i][j*2]);p.setInt(4,pres[i][j*2+1]);p.executeUpdate();
                    }
                    try(PreparedStatement p=c.prepareStatement("INSERT INTO marks(student_id,course_code,internal_mark,assignment_mark) VALUES(?,?,?,?)")){
                        p.setString(1,ids[i]);p.setString(2,cc[j]);p.setDouble(3,62+i*4-j*3);p.setDouble(4,70+i*3-j*2);p.executeUpdate();
                    }
                }
                try(PreparedStatement p=c.prepareStatement("INSERT INTO fees(student_id,semester,tuition,lab,library,exam,other,paid,due_date) VALUES(?,?,?,?,?,?,?,?,?)")){
                    p.setString(1,ids[i]);p.setString(2,"Semester 4");p.setDouble(3,42000);p.setDouble(4,3500);p.setDouble(5,1200);p.setDouble(6,1800);p.setDouble(7,1500);p.setDouble(8,i==0?30000:(i==1?50000:0));p.setString(9,"2026-12-15");p.executeUpdate();
                }
            }
            String[][] slots={{"BCA201","Monday","09:00 AM","10:00 AM","Lab 2"},{"BCA202","Tuesday","10:00 AM","11:00 AM","Room 204"},{"BCA203","Wednesday","11:00 AM","12:00 PM","Room 105"},{"BCA201","Thursday","09:00 AM","10:00 AM","Room 204"},{"BCA202","Friday","12:00 PM","01:00 PM","Lab 1"},{"BBA101","Monday","10:00 AM","11:00 AM","Room 110"},{"BBA101","Thursday","01:00 PM","02:00 PM","Room 110"}};
            try(PreparedStatement p=c.prepareStatement("INSERT INTO class_schedule(course_code,day,start_time,end_time,room) VALUES(?,?,?,?,?)")){
                for(String[] a:slots){for(int i=0;i<a.length;i++)p.setString(i+1,a[i]);p.addBatch();}p.executeBatch();
            }
            try(PreparedStatement p=c.prepareStatement("INSERT INTO notices(title,body,audience) VALUES(?,?,?)")){
                p.setString(1,"Welcome to Smart Campus ERP");p.setString(2,"Check your timetable, attendance, fees and notices from your student portal.");p.setString(3,"All");p.executeUpdate();
                p.setString(1,"Library Hours");p.setString(2,"The central library is open Monday to Saturday, 9:00 AM to 6:00 PM.");p.setString(3,"All");p.executeUpdate();
            }
            c.commit();
        }
    }
}
