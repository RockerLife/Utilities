Place the JDBC driver jar here if you want to run from this project folder.

Examples:
- mssql-jdbc-8.4.1.jre8.jar
- jtds-1.3.1.jar

The Java source compiles without this jar because it uses standard java.sql APIs.
The jar is required at runtime so DriverManager can load your configured driver.
