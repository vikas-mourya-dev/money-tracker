# Run Money Tracker on Tomcat on your Windows PC

The backend builds as `target\money-tracker.war`. Deployed to Tomcat 9, the API is at
**http://localhost:8080/money-tracker** (Swagger: http://localhost:8080/money-tracker/swagger-ui).

You need: **Java 17** or newer (for example Eclipse Temurin 17), **Tomcat 9** (the app uses Spring Boot 2.7, the last
version on `javax.servlet`; Tomcat 10 and 11 will **not** work), **PostgreSQL 17**, and **Git for Windows** (for
`openssl` in Git Bash). The examples use port 8080; use your Tomcat's port if it differs.

## 1. Database

Pick one:

- **Docker Desktop**: in `backend`, run `docker compose up -d postgres`. Database, user and password are all
  `moneytracker`. Add `mailpit` to that command if you want a local inbox at http://localhost:8025 instead of Gmail.
- **PostgreSQL installer** (EDB, https://www.postgresql.org/download/windows/): after installing, open *SQL Shell
  (psql)*, sign in as `postgres`, and run:
  ```sql
  CREATE USER moneytracker WITH PASSWORD 'moneytracker';
  CREATE DATABASE moneytracker OWNER moneytracker;
  ```

The app creates every table and the starting data itself (Flyway) the first time it starts.

## 2. Settings file

```bat
cd C:\default-studio\personal\money-tracker\backend
mkdir config
copy tomcat\money-tracker.yml.example config\money-tracker.yml
```

Fill it in with steps 3 to 5. It holds passwords: `config/` is in `.gitignore`, so it is never committed.

## 3. Token keys

The app signs login tokens with an RSA key pair, so logins survive Tomcat restarts. In **Git Bash**:

```bash
cd /c/default-studio/personal/money-tracker/backend/config
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt-private.pem
openssl rsa -in jwt-private.pem -pubout -out jwt-public.pem
```

Open both files in Notepad and paste their contents under `jwt-private-key: |` and `jwt-public-key: |`, each line
indented by 6 spaces as in the example. Without keys the app refuses to start (on purpose).

## 4. Gmail for sending email

Gmail needs an **app password** (your normal password will not work):

1. Turn on 2-Step Verification: https://myaccount.google.com/signinoptions/twosv
2. Create an app password: https://myaccount.google.com/apppasswords, name it `Money Tracker`, and copy the
   16 letters it shows (it is shown once).
3. In `money-tracker.yml`: `username` = your Gmail address, `password` = the 16 letters without spaces, and
   `app.mail.from` = `Money Tracker <your Gmail address>`.

Settings used: `smtp.gmail.com`, port 587, STARTTLS. A free Gmail account can send about 500 emails a day. If a
mail fails, the app retries it up to 5 times; see `logs\catalina.out` for `Email ... failed`.

## 5. Google sign-in (can wait)

1. Open https://console.cloud.google.com/ and create a project, for example `Money Tracker`.
2. **Google Auth Platform > Branding** (older consoles: *OAuth consent screen*): app name, your email as support
   and developer contact. Audience: *External*, and add yourself as a test user while testing.
3. **Clients > Create client > Web application**, name `Money Tracker server`. Copy its **Client ID**
   (`....apps.googleusercontent.com`) into `google-client-ids`. It is not secret. No redirect URIs are needed.
4. When the Android app exists: **Create client > Android**, package `com.vbm.money.tracker`, and the SHA-1 of the
   signing key (`gradlew signingReport` in the Android project prints it). The app then passes the **Web** client ID
   from step 3 to Credential Manager as `serverClientId`; the backend checks tokens against it.

## 6. Build and deploy

```bat
cd C:\default-studio\personal\money-tracker\backend
mvnw.cmd -DskipTests package
copy tomcat\setenv.bat.example "<Tomcat folder>\bin\setenv.bat"
copy target\money-tracker.war "<Tomcat folder>\webapps\"
"<Tomcat folder>\bin\startup.bat"
```

Check http://localhost:8080/money-tracker/actuator/health shows `{"status":"UP"}`. The app's log is
`<Tomcat folder>\logs\money-tracker.log` (a new file each day, kept 30 days); Tomcat's own startup errors go to
`<Tomcat folder>\logs\catalina.<date>.log`. Run from Eclipse, the log is `backend\logs\money-tracker.log`.

To update: build again and copy the new war over the old one; Tomcat redeploys it by itself.

If Tomcat runs as a **Windows service**, `setenv.bat` is ignored: open `bin\tomcat9w.exe`, tab *Java*, and add each
`-D...` option from `setenv.bat` on its own line under *Java Options*.

## Notes

- From the Android emulator, the PC's localhost is `http://10.0.2.2:8080/money-tracker`. Android blocks plain http
  by default, so the debug build will need a network security config that allows it.
- The war also still runs on its own: `java -jar target\money-tracker.war`.
