package campus;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.*;
import java.time.Instant;
import java.util.*;

public class Server {
    static final int PORT=Integer.parseInt(System.getenv().getOrDefault("PORT","8080"));
    static final SecureRandom RNG=new SecureRandom();
    static String enc(String s){try{return URLEncoder.encode(s==null?"":s,"UTF-8");}catch(Exception e){return "";}}
    static String dec(String s){try{return URLDecoder.decode(s,"UTF-8");}catch(Exception e){return "";}}
    static Map<String,String> params(String raw){
        Map<String,String> m=new HashMap<>(); if(raw==null)return m;
        for(String p:raw.split("&")){String[] a=p.split("=",2);m.put(dec(a[0]),a.length>1?dec(a[1]):"");}return m;
    }
    static String body(HttpExchange x)throws IOException{return new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);}
    static void send(HttpExchange x,int status,String type,String value)throws IOException{
        byte[] b=value.getBytes(StandardCharsets.UTF_8);x.getResponseHeaders().set("Content-Type",type+"; charset=utf-8");
        x.getResponseHeaders().set("X-Content-Type-Options","nosniff");x.getResponseHeaders().set("Cache-Control","no-store");
        x.sendResponseHeaders(status,b.length);try(OutputStream o=x.getResponseBody()){o.write(b);}
    }
    static String json(String s){return "\""+(s==null?"":s).replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n").replace("\r","")+"\"";}
    static String obj(Map<String,?> m){StringJoiner j=new StringJoiner(",","{","}");m.forEach((k,v)->j.add(json(k)+":"+value(v)));return j.toString();}
    static String rows(ResultSet rs)throws Exception{
        List<Map<String,Object>> list=new ArrayList<>();ResultSetMetaData md=rs.getMetaData();
        while(rs.next()){Map<String,Object> m=new LinkedHashMap<>();for(int i=1;i<=md.getColumnCount();i++)m.put(md.getColumnLabel(i),rs.getObject(i));list.add(m);}return value(list);
    }
    static String query(String sql,Object... args)throws Exception{
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(sql)){
            for(int i=0;i<args.length;i++)p.setObject(i+1,args[i]);
            try(ResultSet r=p.executeQuery()){return rows(r);}
        }
    }
    static int update(String sql,Object... args)throws Exception{
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(sql)){
            for(int i=0;i<args.length;i++)p.setObject(i+1,args[i]);return p.executeUpdate();
        }
    }
    static String cookie(HttpExchange x){
        List<String> cs=x.getRequestHeaders().get("Cookie");if(cs==null)return null;
        for(String c:cs)for(String part:c.split(";")){String[] a=part.trim().split("=",2);if(a.length==2&&a[0].equals("CAMPUS_SESSION"))return a[1];}
        return null;
    }
    static Map<String,Object> user(HttpExchange x)throws Exception{
        String t=cookie(x);if(t==null)return null;
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("SELECT u.id,u.username,u.role,u.student_id FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token=? AND s.expires_at>?")){
            p.setString(1,t);p.setLong(2,Instant.now().getEpochSecond());try(ResultSet r=p.executeQuery()){
                if(!r.next())return null;Map<String,Object> m=new HashMap<>();m.put("id",r.getInt(1));m.put("username",r.getString(2));m.put("role",r.getString(3));m.put("studentId",r.getString(4));return m;
            }
        }
    }
    static boolean admin(Map<String,Object> u){return u!=null&&"ADMIN".equals(u.get("role"));}
    static void require(HttpExchange x,boolean adminOnly)throws Exception{
        Map<String,Object> u=user(x);if(u==null)throw new AuthError(401,"Please log in");
        if(adminOnly&&!admin(u))throw new AuthError(403,"Administrator access required");
    }
    static class AuthError extends Exception{int code;AuthError(int c,String m){super(m);code=c;}}
    static void handle(HttpExchange x)throws IOException{
        try{
            String path=x.getRequestURI().getPath(), method=x.getRequestMethod();
            if(path.equals("/")||path.equals("/index.html")){serve(x,"index.html");return;}
            if(path.startsWith("/assets/")){serve(x,path.substring(8));return;}
            Map<String,String> p=params(method.equals("GET")?x.getRequestURI().getRawQuery():body(x));
            if(path.equals("/api/login")&&method.equals("POST")){
                String un=p.getOrDefault("username",""),pw=p.getOrDefault("password","");
                try(Connection c=Database.open();PreparedStatement q=c.prepareStatement("SELECT id,password_hash,salt FROM users WHERE username=?")){
                    q.setString(1,un);try(ResultSet r=q.executeQuery()){
                        if(!r.next()||!Database.verify(pw,r.getString(3),r.getString(2))){send(x,401,"application/json","{\"error\":\"Invalid username or password\"}");return;}
                        byte[] b=new byte[32];RNG.nextBytes(b);String token=Base64.getUrlEncoder().withoutPadding().encodeToString(b);
                        try(PreparedStatement ins=c.prepareStatement("INSERT INTO sessions(token,user_id,expires_at) VALUES(?,?,?)")){
                            ins.setString(1,token);ins.setInt(2,r.getInt(1));ins.setLong(3,Instant.now().getEpochSecond()+43200);ins.executeUpdate();
                        }
                        x.getResponseHeaders().add("Set-Cookie","CAMPUS_SESSION="+token+"; HttpOnly; SameSite=Lax; Path=/; Max-Age=43200");
                        send(x,200,"application/json","{\"ok\":true}");return;
                    }
                }
            }
            if(path.equals("/api/register")&&method.equals("POST")){
                String sid=p.getOrDefault("studentId","").trim(),un=p.getOrDefault("username","").trim(),pw=p.getOrDefault("password","");
                if(!sid.matches("S[0-9]{3}")||un.length()<3||pw.length()<8){send(x,400,"application/json","{\"error\":\"Use a valid sample Student ID (e.g. S001), username (3+ characters) and password (8+ characters).\"}");return;}
                try(Connection c=Database.open()){
                    try(PreparedStatement q=c.prepareStatement("SELECT 1 FROM students WHERE student_id=?")){q.setString(1,sid);try(ResultSet r=q.executeQuery()){if(!r.next()){send(x,400,"application/json","{\"error\":\"Student ID not found. Ask the administrator to add your record.\"}");return;}}}
                    Database.createUser(c,un,pw,"STUDENT",sid);send(x,200,"application/json","{\"ok\":true}");return;
                }catch(SQLException e){send(x,409,"application/json","{\"error\":\"Username already exists or registration failed\"}");return;}
            }
            if(path.equals("/api/logout")&&method.equals("POST")){
                String t=cookie(x);if(t!=null)update("DELETE FROM sessions WHERE token=?",t);
                x.getResponseHeaders().add("Set-Cookie","CAMPUS_SESSION=; HttpOnly; SameSite=Lax; Path=/; Max-Age=0");send(x,200,"application/json","{\"ok\":true}");return;
            }
            Map<String,Object> u=user(x);
            if(path.equals("/api/me")){if(u==null){send(x,401,"application/json","{\"error\":\"Login required\"}");return;}send(x,200,"application/json",obj(u));return;}
            if(u==null){send(x,401,"application/json","{\"error\":\"Login required\"}");return;}
            String sid=String.valueOf(u.get("studentId"));
            if(path.equals("/api/dashboard")){
                if(admin(u)){
                    Map<String,Object> m=new LinkedHashMap<>();
                    m.put("students",query("SELECT COUNT(*) n FROM students"));m.put("lowAttendance",query("SELECT COUNT(*) n FROM (SELECT student_id, SUM(present)*100.0/NULLIF(SUM(total),0) a FROM attendance GROUP BY student_id) WHERE a<75"));
                    m.put("openComplaints",query("SELECT COUNT(*) n FROM complaints WHERE status NOT IN ('Resolved','Closed')"));m.put("pendingLeaves",query("SELECT COUNT(*) n FROM leaves WHERE status='Pending'"));
                    send(x,200,"application/json",obj(m));
                }else{
                    Map<String,Object> m=new LinkedHashMap<>();m.put("profile",query("SELECT * FROM students WHERE student_id=?",sid));
                    m.put("attendance",query("SELECT a.course_code,c.title,a.present,a.total,ROUND(a.present*100.0/NULLIF(a.total,0),1) percentage FROM attendance a LEFT JOIN courses c ON c.code=a.course_code WHERE a.student_id=?",sid));
                    m.put("marks",query("SELECT m.course_code,c.title,m.internal_mark,m.assignment_mark FROM marks m LEFT JOIN courses c ON c.code=m.course_code WHERE m.student_id=?",sid));
                    m.put("fees",query("SELECT * FROM fees WHERE student_id=?",sid));
                    send(x,200,"application/json",obj(m));
                }return;
            }
            if(path.equals("/api/students")&&method.equals("GET")){require(x,true);send(x,200,"application/json",query("SELECT s.*,COALESCE(ROUND(SUM(a.present)*100.0/NULLIF(SUM(a.total),0),1),0) attendance FROM students s LEFT JOIN attendance a ON a.student_id=s.student_id GROUP BY s.student_id ORDER BY s.student_id"));return;}
            if(path.equals("/api/student/save")&&method.equals("POST")){require(x,true);
                String id=p.get("studentId"),name=p.get("name");if(id==null||!id.matches("S[0-9]{3}")||name==null||name.isBlank()){send(x,400,"application/json","{\"error\":\"Student ID and name are required\"}");return;}
                update("INSERT INTO students(student_id,name,department,year,email,phone,guardian) VALUES(?,?,?,?,?,?,?) ON CONFLICT(student_id) DO UPDATE SET name=excluded.name,department=excluded.department,year=excluded.year,email=excluded.email,phone=excluded.phone,guardian=excluded.guardian",id,name,p.get("department"),p.get("year"),p.get("email"),p.get("phone"),p.get("guardian"));
                send(x,200,"application/json","{\"ok\":true}");return;
            }
            if(path.equals("/api/marks")&&method.equals("GET")){send(x,200,"application/json",admin(u)?query("SELECT m.*,s.name,c.title FROM marks m JOIN students s ON s.student_id=m.student_id LEFT JOIN courses c ON c.code=m.course_code ORDER BY s.student_id"):query("SELECT m.*,c.title FROM marks m LEFT JOIN courses c ON c.code=m.course_code WHERE m.student_id=?",sid));return;}
            if(path.equals("/api/marks/update")&&method.equals("POST")){require(x,true);double internal=Double.parseDouble(p.getOrDefault("internal","0")),assignment=Double.parseDouble(p.getOrDefault("assignment","0"));if(internal<0||internal>100||assignment<0||assignment>100){send(x,400,"application/json","{\"error\":\"Marks must be between 0 and 100\"}");return;}update("UPDATE marks SET internal_mark=?,assignment_mark=? WHERE student_id=? AND course_code=?",internal,assignment,p.get("studentId"),p.get("courseCode"));send(x,200,"application/json","{\"ok\":true}");return;}
            if(path.equals("/api/attendance")&&method.equals("GET")){require(x,true);send(x,200,"application/json",query("SELECT a.*,s.name,c.title FROM attendance a JOIN students s ON s.student_id=a.student_id LEFT JOIN courses c ON c.code=a.course_code ORDER BY s.student_id"));return;}
            if(path.equals("/api/attendance/update")&&method.equals("POST")){require(x,true);int pr=Integer.parseInt(p.getOrDefault("present","0")),tot=Integer.parseInt(p.getOrDefault("total","0"));if(pr<0||tot<1||pr>tot){send(x,400,"application/json","{\"error\":\"Check present and total class counts\"}");return;}update("UPDATE attendance SET present=?,total=? WHERE student_id=? AND course_code=?",pr,tot,p.get("studentId"),p.get("courseCode"));send(x,200,"application/json","{\"ok\":true}");return;}
            if(path.equals("/api/fees")&&method.equals("GET")){send(x,200,"application/json",admin(u)?query("SELECT f.*,s.name FROM fees f JOIN students s ON s.student_id=f.student_id ORDER BY f.student_id"):query("SELECT * FROM fees WHERE student_id=?",sid));return;}
            if(path.equals("/api/fees/update")&&method.equals("POST")){require(x,true);double paid=Double.parseDouble(p.getOrDefault("paid","0"));if(paid<0){send(x,400,"application/json","{\"error\":\"Paid amount cannot be negative\"}");return;}update("UPDATE fees SET paid=? WHERE id=?",paid,Integer.parseInt(p.get("id")));send(x,200,"application/json","{\"ok\":true}");return;}
            if(path.equals("/api/complaints")&&method.equals("GET")){send(x,200,"application/json",admin(u)?query("SELECT c.*,s.name FROM complaints c JOIN students s ON s.student_id=c.student_id ORDER BY c.id DESC"):query("SELECT * FROM complaints WHERE student_id=? ORDER BY id DESC",sid));return;}
            if(path.equals("/api/complaints")&&method.equals("POST")){
                String subject=p.getOrDefault("subject","").trim(),text=p.getOrDefault("body","").trim();if(subject.isEmpty()||text.length()<8){send(x,400,"application/json","{\"error\":\"Enter a subject and a description of at least 8 characters\"}");return;}
                String low=(subject+" "+text).toLowerCase(),cat="General",priority="Normal";
                if(low.matches(".*(fee|payment|scholarship|refund).*"))cat="Accounts";
                else if(low.matches(".*(wifi|internet|computer|lab|projector).*"))cat="IT / Laboratory";
                else if(low.matches(".*(class|teacher|exam|marks|assignment).*"))cat="Academics";
                else if(low.matches(".*(hostel|room|water|mess|food).*"))cat="Hostel / Facilities";
                if(low.matches(".*(urgent|unsafe|emergency|immediately).*"))priority="High";
                update("INSERT INTO complaints(student_id,subject,body,category,priority) VALUES(?,?,?,?,?)",sid,subject,text,cat,priority);
                send(x,200,"application/json","{\"ok\":true,\"category\":"+json(cat)+",\"priority\":"+json(priority)+"}");return;
            }
            if(path.equals("/api/complaints/status")&&method.equals("POST")){require(x,true);String status=p.get("status");if(!List.of("Submitted","In Progress","Resolved","Closed").contains(status)){send(x,400,"application/json","{\"error\":\"Invalid status\"}");return;}update("UPDATE complaints SET status=? WHERE id=?",status,Integer.parseInt(p.get("id")));send(x,200,"application/json","{\"ok\":true}");return;}
            if(path.equals("/api/leaves")&&method.equals("GET")){send(x,200,"application/json",admin(u)?query("SELECT l.*,s.name FROM leaves l JOIN students s ON s.student_id=l.student_id ORDER BY l.id DESC"):query("SELECT * FROM leaves WHERE student_id=? ORDER BY id DESC",sid));return;}
            if(path.equals("/api/leaves")&&method.equals("POST")){String from=p.get("fromDate"),to=p.get("toDate"),reason=p.getOrDefault("reason","").trim();if(from==null||to==null||reason.length()<5){send(x,400,"application/json","{\"error\":\"Enter dates and a reason\"}");return;}update("INSERT INTO leaves(student_id,from_date,to_date,reason) VALUES(?,?,?,?)",sid,from,to,reason);send(x,200,"application/json","{\"ok\":true}");return;}
            if(path.equals("/api/leaves/status")&&method.equals("POST")){require(x,true);String status=p.get("status");if(!List.of("Approved","Rejected","Pending").contains(status)){send(x,400,"application/json","{\"error\":\"Invalid status\"}");return;}update("UPDATE leaves SET status=? WHERE id=?",status,Integer.parseInt(p.get("id")));send(x,200,"application/json","{\"ok\":true}");return;}
            if(path.equals("/api/notices")&&method.equals("GET")){send(x,200,"application/json",query("SELECT * FROM notices WHERE audience='All' OR audience=? ORDER BY id DESC",admin(u)?"Admin":"Student"));return;}
            if(path.equals("/api/notices")&&method.equals("POST")){require(x,true);String title=p.getOrDefault("title","").trim(),body=p.getOrDefault("body","").trim();if(title.isEmpty()||body.isEmpty()){send(x,400,"application/json","{\"error\":\"Title and message required\"}");return;}update("INSERT INTO notices(title,body,audience) VALUES(?,?,?)",title,body,p.getOrDefault("audience","All"));send(x,200,"application/json","{\"ok\":true}");return;}
            if(path.equals("/api/timetable")){
                if(admin(u)) send(x,200,"application/json",query("SELECT t.*,c.title,c.faculty FROM class_schedule t JOIN courses c ON c.code=t.course_code ORDER BY CASE t.day WHEN 'Monday' THEN 1 WHEN 'Tuesday' THEN 2 WHEN 'Wednesday' THEN 3 WHEN 'Thursday' THEN 4 WHEN 'Friday' THEN 5 ELSE 6 END,t.start_time"));
                else send(x,200,"application/json",query("SELECT t.*,c.title,c.faculty FROM class_schedule t JOIN courses c ON c.code=t.course_code JOIN students s ON s.student_id=? WHERE (s.department='BCA' AND t.course_code LIKE 'BCA%') OR (s.department='BBA' AND t.course_code LIKE 'BBA%') ORDER BY CASE t.day WHEN 'Monday' THEN 1 WHEN 'Tuesday' THEN 2 WHEN 'Wednesday' THEN 3 WHEN 'Thursday' THEN 4 WHEN 'Friday' THEN 5 ELSE 6 END,t.start_time",sid));
                return;
            }
            if(path.equals("/api/analytics")){require(x,true);Map<String,Object> m=new LinkedHashMap<>();m.put("students",query("SELECT COUNT(*) n FROM students"));m.put("attendance",query("SELECT ROUND(AVG(present*100.0/NULLIF(total,0)),1) avgAttendance FROM attendance"));m.put("complaints",query("SELECT status,COUNT(*) count FROM complaints GROUP BY status"));m.put("fees",query("SELECT SUM(tuition+lab+library+exam+other) billed,SUM(paid) collected FROM fees"));m.put("ml",CampusML.metrics());send(x,200,"application/json",obj(m));return;}
            if(path.equals("/api/assistant")&&method.equals("POST")){
                String question=p.getOrDefault("message","").trim();String q=question.toLowerCase();String context=assistant(q,u);
                String answer=OllamaAI.answer(question,context,context);
                send(x,200,"application/json","{\"answer\":"+json(answer)+"}");return;
            }
            if(path.equals("/api/support-indicators")){require(x,true);List<Map<String,Object>> list=new ArrayList<>();
                try(Connection c=Database.open();PreparedStatement p1=c.prepareStatement("SELECT s.student_id,s.name,COALESCE(AVG(a.present*100.0/NULLIF(a.total,0)),0) att,COALESCE(AVG(m.internal_mark),0) marks,COALESCE(AVG(m.assignment_mark),0) assn FROM students s LEFT JOIN attendance a ON a.student_id=s.student_id LEFT JOIN marks m ON m.student_id=s.student_id GROUP BY s.student_id")){
                    try(ResultSet r=p1.executeQuery()){while(r.next()){Map<String,Object> row=new LinkedHashMap<>();row.put("studentId",r.getString(1));row.put("name",r.getString(2));row.putAll(CampusML.assess(r.getDouble(3),r.getDouble(4),r.getDouble(5)));row.put("attendance",Math.round(r.getDouble(3)));row.put("marks",Math.round(r.getDouble(4)));list.add(row);}}
                }send(x,200,"application/json",value(list));return;
            }
            send(x,404,"application/json","{\"error\":\"Not found\"}");
        }catch(AuthError e){try{send(x,e.code,"application/json","{\"error\":"+json(e.getMessage())+"}");}catch(Exception ignored){}}
        catch(Exception e){e.printStackTrace();try{send(x,500,"application/json","{\"error\":\"Server error: "+e.getMessage().replace("\"","'")+"\"}");}catch(Exception ignored){}}
    }
    static String assistant(String q,Map<String,Object> u)throws Exception{
        if(q.contains("my attendance")||q.contains("attendance")){
            if(!admin(u)){String r=query("SELECT ROUND(SUM(present)*100.0/NULLIF(SUM(total),0),1) pct FROM attendance WHERE student_id=?",u.get("studentId"));return "Your attendance summary: "+r+". The sample alert threshold is 75%. Contact your faculty/office to confirm official attendance records.";}
            return "Administrator view: open Attendance Management to review course-wise attendance, or Student Support Analytics to identify students who may need a supportive check-in.";
        }
        if(q.contains("my fee")||q.contains("fee")||q.contains("payment")){
            if(!admin(u))return "Your fee records: "+query("SELECT semester,tuition,lab,library,exam,other,paid,(tuition+lab+library+exam+other-paid) due,due_date FROM fees WHERE student_id=?",u.get("studentId"))+". This portal records sample fee status; it does not process online payments.";
            return "Open Fee Management to view each student's billed amount, amount recorded as paid, and balance due. Payment entries here are administrative records only.";
        }
        if(q.contains("complaint"))return admin(u)?"Open Complaint Desk to review submitted issues, suggested categories and update their status.":"You can submit a complaint from Complaint Desk and track its status from your portal.";
        if(q.contains("leave"))return "Use Leave Applications to submit a date range and reason. Administrators can approve or reject requests.";
        if(q.contains("risk")||q.contains("support")||q.contains("marks")){
            if(!admin(u))return "Your academic summary is "+query("SELECT course_code,internal_mark,assignment_mark FROM marks WHERE student_id=?",u.get("studentId"))+". These are educational progress indicators, not a judgement of ability. Speak with your faculty for support.";
            return "Student Support Analytics combines attendance, internal marks and assignment marks to flag where a supportive academic check-in may help. The model is trained on synthetic sample data.";
        }
        if(q.contains("library"))return "Sample campus information: the central library is open Monday to Saturday, 9:00 AM to 6:00 PM. Confirm holiday timings with the library office.";
        if(q.contains("timetable")||q.contains("course"))return "Available course list: "+query("SELECT code,title,faculty FROM courses ORDER BY code")+". Confirm your personal class timetable with the department.";
        if(q.contains("hello")||q.contains("hi"))return "Hello! I'm Campus AI Assistant. Ask me about attendance, fees, complaints, leave, courses or campus services.";
        return "I can help with attendance, fee records, complaints, leave applications, courses, library information and academic support indicators. Ask a specific question, and I'll use the information your account is permitted to access.";
    }
    static String value(Object o){return o==null?"null":o instanceof String?json((String)o):o instanceof Number||o instanceof Boolean?o.toString():o instanceof Map?obj((Map<String,?>)o):o instanceof List?((List<?>)o).stream().map(Server::value).reduce("[",(a,b)->a.equals("[")?a+b:a+","+b)+"]":json(o.toString());}
    static void serve(HttpExchange x,String file)throws IOException{
        File f=new File("web",file);if(!f.getCanonicalPath().startsWith(new File("web").getCanonicalPath())||!f.exists()||f.isDirectory()){send(x,404,"text/plain","Not found");return;}
        String type=file.endsWith(".css")?"text/css":file.endsWith(".js")?"application/javascript":"text/html";
        send(x,200,type,new String(java.nio.file.Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));
    }
    public static void main(String[] args)throws Exception{
        Database.init();
        HttpServer s=HttpServer.create(new InetSocketAddress("127.0.0.1",PORT),0);
        s.createContext("/",Server::handle);s.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(12));
        System.out.println("Smart Campus ERP started at http://127.0.0.1:"+PORT);
        System.out.println("Demo admin: admin / Admin@12345");s.start();
    }
}
