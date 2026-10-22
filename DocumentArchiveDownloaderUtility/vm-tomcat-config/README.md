# Tomcat 8.5 VM migration draft

For the current domain-free demo, use [DEMO_HTTPS_SETUP.md](DEMO_HTTPS_SETUP.md). It configures HTTP on port 80 and two port 443 connectors with self-signed keystores on the VM's existing `.11` and `.12` IP addresses.

If using the `server.xml` from Downloads that binds HTTP to `192.168.100.118`, use [server.demo.corrected.xml](server.demo.corrected.xml) as the corrected port 80 demo template. Replace both password placeholders and verify the keystore files before installing it.

For the full multi-IP setup, use [COMPLETE_SETUP.md](COMPLETE_SETUP.md) with [server.multi-ip.xml](server.multi-ip.xml). The file below is the earlier HTTP-only draft.

`server.xml` adapts the supplied configuration to the VM's single-IP, HTTP-only setup. It keeps the `localhost` host and the two portal hosts with all nine application contexts and their JNDI resources. Five resources were normalized to Tomcat JDBC pool property names. It uses one connector on port 8080. The duplicate HTTPS connectors, AJP connector, obsolete `Logger` elements, and bindings to `192.168.100.x` were omitted.

Do not replace the VM's working `conf/server.xml` until these prerequisites are met:

1. Put unpacked application directories under the VM's Tomcat base directory:
   - `accountant_webapps`: `AccountantIns`, `RatingEngine`, `ReRatingService`, `SecureOne`
   - `lawyers_webapps`: `LawyersInsUI`, `LawyersInsH`, `WebhookPG`, `LawyersIns`, `MeasurementReportServices`
2. Add the jTDS JDBC driver JAR to Tomcat's `lib` directory. Check that the VM can reach the database at `192.168.100.119:1433` and that each application has its required database credentials. The supplied file does not include those credentials.
3. On the host, map both portal names to `192.168.182.128` in DNS or the Windows hosts file. The names select different Tomcat virtual hosts; opening the IP address alone selects `localhost`.
4. Back up the VM's current `conf/server.xml`, copy this draft to that location, restart Tomcat, and check its startup log. Test `http://portal.protexureaccountants.com:8080/AccountantIns/` and `http://portal.protexurelawyers.com:8080/LawyersIns/` from the host.

HTTPS is intentionally absent: the VM has neither keystore. With one VM IP, both certificates must be configured on one TLS connector using Tomcat 8.5 SNI after the keystores are available. The attached file's separate port-443 connectors bound to different IPs cannot be copied to this VM.
