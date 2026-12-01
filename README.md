# Smart AI-Powered Campus ERP — Advanced + Integrated AI

A Java 17 campus ERP project with student/admin accounts, persistent SQLite storage, role-protected operations, an ERP-aware assistant, optional local generative AI through Ollama, complaint text classification and an educational ML support indicator.

## Architecture

- **Frontend:** HTML, CSS and JavaScript single-page ERP portal.
- **Backend:** Java 17 `HttpServer` exposing JSON APIs.
- **Authentication:** salted PBKDF2-HMAC-SHA256 password hashes, random server-side sessions and HttpOnly session cookie.
- **Database:** SQLite via Xerial JDBC. The database file `campus_erp.db` is created automatically and stores users, student profiles, courses, class schedule, attendance, marks, fees, complaints, leave applications, notices and sessions.
- **Integrated AI assistant:** The Java backend sends the current user's question plus only the permitted ERP context to a local Ollama model (default `llama3.2:3b`). If Ollama is not running or the model is unavailable, the built-in grounded ERP assistant answers instead. No cloud API key is needed.
- **NLP-style complaint classification:** suggests a category, department and priority from complaint text; administrators review the suggestion.
- **ML demonstration:** logistic-regression + decision-tree-style ensemble estimates academic support areas from sample attendance and marks.

## Student modules

- Personal dashboard and profile
- Subject-wise attendance and low-attendance warning
- Academic marks and course details
- Semester fee breakdown and recorded paid/due amount
- Complaint submission and status tracking
- Leave application and status tracking
- Timetable and campus notices
- Campus AI Assistant for permitted personal ERP information and campus FAQs

## Administrator modules

- Campus overview and summary indicators
- Student directory and add/update student records
- Attendance management
- Academic records and marks management
- Fee record management
- Complaint desk and status updates
- Leave approval/rejection
- Publish campus notices
- Student support analytics and model information
- Campus AI Assistant for administrative workflows and campus FAQs

## Windows CMD setup

1. Extract the ZIP.
2. Open CMD in this folder. Example:
   ```cmd
   cd /d E:\Projects\Smart_Campus_ERP_Advanced
   ```
3. Set your JDK path for this CMD window (adjust only if your JDK is in another folder):
   ```cmd
   set "JAVA_HOME=E:\jdk-17.0.21.10002-hotspot"
   set "PATH=%JAVA_HOME%\bin;%PATH%"
   java -version
   javac -version
   ```
4. Run:
   ```cmd
   run.bat
   ```
   On first run, the script downloads SQLite JDBC and its logging libraries. Internet is required for this one-time setup. It compiles the Java source, creates `campus_erp.db`, seeds fictional sample records and starts the server.
5. Open **http://127.0.0.1:8080** in Chrome. Keep CMD open while using the ERP.

## Integrated AI setup (optional but recommended)

The ERP works without Ollama using its built-in, database-aware assistant. To enable generative local AI:

1. Install Ollama for Windows if it is not already installed.
2. In CMD, download the model once:
   ```cmd
   ollama pull llama3.2:3b
   ```
3. Ensure Ollama is running. Test it with:
   ```cmd
   ollama list
   curl http://localhost:11434/api/tags
   ```
4. Start the ERP with `run.bat`. The AI Assistant will use Ollama automatically at `http://127.0.0.1:11434`.

Optional model/server overrides before `run.bat`:
```cmd
set OLLAMA_MODEL=llama3.2:3b
set OLLAMA_URL=http://127.0.0.1:11434
run.bat
```

The assistant is instructed to answer only from context the signed-in role is permitted to see. Student requests are scoped to that student's own records. If the local model is unavailable, the ERP automatically uses its built-in assistant.

## Demo accounts

- **Admin:** username `admin`, password `Admin@12345`
- **Student:** choose **Create student account** on the login page; use a seeded Student ID such as `S001`, `S002`, `S003` or `S004`, then create a username and password of at least 8 characters.

## Database

`campus_erp.db` is created in the project folder. It stores login accounts, student profiles, courses, schedule, attendance, marks, fees, complaints, leave applications, notices and sessions. Records remain after the application is closed. Back up this file before replacing or resetting the project.

## Important project limitations

- This is a BCA/classroom demonstration, not a production college ERP. Sample students, attendance, marks and fee amounts are fictional.
- Fee management records payment status only; it does not process real online payments.
- ML support indicators use synthetic demonstration data. They are not validated predictions and must not be used to punish, rank, exclude, grade or make high-stakes decisions about students. Use them only as prompts for supportive human review.
- Complaint classification is a suggestion; administrators must review submissions.
- Ollama-generated answers can be incorrect. Verify official dates, policies and amounts with the college office.
- Before real deployment, add HTTPS, CSRF protection, rate limiting, audit logs, backups, institutional access policies, privacy review, stronger session management and security testing. Do not expose this local demo to the public internet.

## Main source files

- `src/campus/Server.java` — HTTP server, authentication routes, role-protected ERP APIs and assistant endpoint
- `src/campus/Database.java` — SQLite schema, demo seed data and password hashing
- `src/campus/OllamaAI.java` — local LLM connection and safe fallback handling
- `src/campus/CampusML.java` — synthetic-data academic support indicator
- `src/campus/ComplaintClassifier.java` — complaint text classification
- `web/index.html`, `web/app.js`, `web/style.css` — ERP interface
