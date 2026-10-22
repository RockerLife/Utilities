# Reproduce the supplied Tomcat configuration on the Windows VM

This guide targets **Tomcat 8.5 on the Windows VMware VM**. The host has VMnet8 `192.168.182.1/24`; the VM now has `192.168.182.10`, `.11`, `.12`, and `.128` with NAT gateway `192.168.182.2`. The supplied file was written for a different machine on `192.168.100.0/24`. This guide uses [server.multi-ip.xml](server.multi-ip.xml) as a corrected starting point. The file is a **template**, not a file to install before the prerequisites below are complete. For the current certificate-only demo, use [DEMO_HTTPS_SETUP.md](DEMO_HTTPS_SETUP.md) instead.

## 1. What the supplied file does

| Part | Purpose | Migration decision |
| --- | --- | --- |
| `Server port="8005"` | Local Tomcat shutdown listener | Retained. |
| `Listener` elements | Startup logging, APR/TLS integration, leak prevention, and resource lifecycle | Retained from the source. APR can log an informational warning if its native library is absent. |
| `GlobalNamingResources` and `UserDatabaseRealm` | Read users and roles from `conf/tomcat-users.xml` | Retained. |
| HTTP connector on `192.168.100.118:80` | Serves HTTP | Replaced by port 80 on all VM addresses. Port 8080 is retained for the existing VM Tomcat URL. |
| AJP connector on `0.0.0.0:8009` with `secretRequired="false"` | Integrates with a separate front-end web server | Omitted because no AJP front end was specified; this setting would expose an unauthenticated AJP listener. |
| Two HTTPS connectors on `192.168.100.171:443` and `192.168.100.121:443` | Serve two certificates on two IPs | Replaced by `192.168.182.11:443` and `192.168.182.12:443` in the template. |
| Two more HTTPS connectors nested inside `Engine` | Duplicates the same port/IP pairs | Removed. Connectors belong under `Service`, not `Engine`. |
| `Engine`, `LockOutRealm`, `localhost` host | Routes requests to virtual hosts and authenticates Manager users | Retained. |
| Accountants and lawyers `Host` elements | Separate apps by HTTP host name and application base directory | Retained. Their explicit `Context` entries use `autoDeploy="false"` and `deployOnStartup="false"` to avoid duplicate deployment. |
| Nine `Context` elements | Map URLs to nine unpacked application directories | Retained with their paths and behavior settings. |
| Six `Resource` elements | JNDI database pools | Names and JDBC URLs retained. Five resources using Tomcat JDBC pool were translated to supported pool properties; the sixth uses Tomcat's default DBCP pool and remains as supplied. The VM still needs the driver, credentials, and database route. |
| Six legacy `Logger` elements | Per-application logging | Removed. Use Tomcat 8.5 logging under `logs`. |

The source requests TLS 1.0/1.1/1.2. The template enables **TLS 1.2** for compatibility with a typical Tomcat 8.5 Java runtime. It does not enable TLS 1.0 or 1.1. A newer Java runtime may also support TLS 1.3 after validation.

## 2. Choose unused VMnet8 addresses (already done on this VM)

On the **host**, open VMware Workstation **Edit → Virtual Network Editor → Change Settings → VMnet8**. Record its subnet, NAT gateway, and DHCP range. Keep the VM network adapter in **NAT** mode. The example below assumes these three addresses are unused and outside that DHCP range:

| Role | Example address |
| --- | --- |
| VM primary / HTTP | `192.168.182.10` |
| Accountants HTTPS | `192.168.182.11` |
| Lawyers HTTPS | `192.168.182.12` |

Do **not** assign `.1` (host) or `.2` (NAT gateway), and do not assign addresses already leased to other VMs. If `.10`–`.12` are unavailable, choose three other unused addresses in `192.168.182.0/24` and replace them everywhere in the template and guide. The VM console will remain available while its network address changes.

Inside the **VM**, record `ipconfig /all`, especially the DNS servers. Then, in an **Administrator Command Prompt**, using the actual VM adapter name if it is not `Ethernet0`:

```bat
netsh interface ipv4 set address name="Ethernet0" static 192.168.182.10 255.255.255.0 192.168.182.2
netsh interface ipv4 add address name="Ethernet0" address=192.168.182.11 mask=255.255.255.0 skipassource=true
netsh interface ipv4 add address name="Ethernet0" address=192.168.182.12 mask=255.255.255.0 skipassource=true
ipconfig /all
```

Set the VM's DNS servers to the values recorded before switching from DHCP. The secondary IPs must have **no additional default gateway**. The `skipassource` setting keeps outbound traffic using the primary address unless an application explicitly selects a secondary address.

The VM screenshot shows `.128` still assigned, so its port 8080 URL can remain available. Verify it with `http://192.168.182.128:8080/`.

If you must keep the **original** `192.168.100.118`, `.171`, and `.121` addresses, the VM needs an adapter bridged to the real `192.168.100.0/24` network, with those addresses reserved for it and the correct gateway for that network. Do not add `192.168.100.x` addresses to the current VMnet8 NAT adapter; its subnet and gateway are `192.168.182.0/24` and `192.168.182.2`.

## 3. Prepare the application bases

Let `CATALINA_BASE` mean the directory whose `conf` folder contains the VM's currently working `server.xml`; for example, `C:\Tomcat8`. Create these directories alongside `webapps`:

```text
CATALINA_BASE/
  webapps/                         existing localhost apps and Manager
  accountant_webapps/
    AccountantIns/
    RatingEngine/
    ReRatingService/
    SecureOne/
  lawyers_webapps/
    LawyersInsUI/
    LawyersInsH/
    WebhookPG/
    LawyersIns/
    MeasurementReportServices/
  conf/
    certs/
```

Copy each **unpacked** application into its matching directory. A valid unpacked web app has a `WEB-INF` directory. If you only have a WAR, expand it into the named directory with the JDK's `jar -xf`; do not place a second copy in the default `webapps` folder. Ensure the Windows account running the Tomcat service can read these directories. The template declares all nine contexts directly in `server.xml`, so automatic deployment is disabled for those two hosts.

## 4. Prepare the database dependency

The source points its six JNDI resources at SQL Server `192.168.100.119:1433`:

| App | JNDI resource | Database |
| --- | --- | --- |
| `AccountantIns` | `jdbc/accinsurancedb` | `accinsurancedb` |
| `RatingEngine` | `jdbc/ratingdb` | `ratingdb` |
| `ReRatingService` | `jdbc/reratingdb` | `accinsurancedb` |
| `SecureOne` | `jdbc/p1_secureonedb` | `SECUREONEDBFORJAVA` |
| `LawyersIns` | `jdbc/lawyersinsurancedb` | `accinsurancedb` |
| `MeasurementReportServices` | `jdbc/lawyersinsurancereportdb` | `accinsurancedb_dwh` |

The original five Tomcat JDBC pool resources mixed in names from other connection pools. The template maps `maxTotal=20` to Tomcat JDBC's `maxActive=20`, `maxWaitMillis=-1` to `maxWait=-1`, and the checkout/validation settings to `testOnBorrow=true` and `validationQuery=SELECT 1`. The original `ReRatingService` resource has no Tomcat JDBC factory and keeps its DBCP properties. Validate the chosen pool sizes with the applications before production use. [Tomcat JDBC pool properties](https://tomcat.apache.org/tomcat-8.5-doc/jdbc-pool.html)

In the VM:

```powershell
Test-NetConnection 192.168.100.119 -Port 1433
```

The VMnet8 NAT subnet does not itself make `192.168.100.119` reachable. Arrange network/VPN routing to that server or change the JDBC URLs to a database the VM can reach. Copy the **jTDS JDBC driver JAR** used by the existing applications into `CATALINA_BASE\lib`. Confirm the applications' database credentials are available through their normal configuration; the supplied `server.xml` has no JDBC usernames or passwords. Keep the JNDI resource names unchanged because the applications may look them up by those exact names.

## 5. Create two HTTPS keystores

For a **local test**, generate a separate self-signed certificate for each original host name. Run in an Administrator PowerShell in the VM, replacing `C:\Tomcat8` with the actual `CATALINA_BASE`. The commands prompt for a password; choose a different strong password for each file and save them securely.

```powershell
$TomcatBase = 'C:\Tomcat8'
New-Item -ItemType Directory -Force -Path "$TomcatBase\conf\certs"
& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -alias tomcat -keyalg RSA -keysize 3072 -validity 365 -storetype PKCS12 -keystore "$TomcatBase\conf\certs\accountants.p12" -dname "CN=portal.protexureaccountants.com" -ext "SAN=dns:portal.protexureaccountants.com"
& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -alias tomcat -keyalg RSA -keysize 3072 -validity 365 -storetype PKCS12 -keystore "$TomcatBase\conf\certs\lawyers.p12" -dname "CN=portal.protexurelawyers.com" -ext "SAN=dns:portal.protexurelawyers.com"
```

If `JAVA_HOME` is not set, use the JDK's actual `keytool.exe` path. Replace `REPLACE_ACCOUNTANTS_PASSWORD` and `REPLACE_LAWYERS_PASSWORD` in the template with the passwords entered. XML-escape any `&`, `<`, or `"` characters in passwords. Limit read access to `conf/server.xml` and `conf/certs` to administrators and the Tomcat service account. Self-signed certificates produce browser trust warnings. For trusted production HTTPS, use CA-issued certificates for both domains and import each private key with its full certificate chain into the corresponding PKCS#12 keystore.

## 6. Install the Tomcat template

Before copying, verify that the chosen secondary IPs in [server.multi-ip.xml](server.multi-ip.xml) match the VM and that the password placeholders are replaced. Check whether ports 80 or 443 are already in use by IIS or another service:

```powershell
Get-NetTCPConnection -State Listen | Where-Object { $_.LocalPort -in 80,443,8080 } | Select-Object LocalAddress,LocalPort,OwningProcess
```

Back up the VM's `CATALINA_BASE\conf\server.xml`. Transfer the template to the VM and replace that file. Restart the Tomcat Windows service through `services.msc`. Check the latest files in `CATALINA_BASE\logs` for connector, certificate, and application deployment errors. A correct XML file alone does not prove that Tomcat or the nine apps started.

In an Administrator PowerShell in the VM, allow the **host only** to connect to HTTP and HTTPS:

```powershell
New-NetFirewallRule -DisplayName 'Tomcat VMnet8 HTTP HTTPS' -Direction Inbound -Action Allow -Protocol TCP -LocalPort 80,443 -RemoteAddress 192.168.182.1
```

Keep the existing port 8080 rule if you still use Manager from the host. If other machines must reach the VM, plan Bridged networking or explicit VMware NAT port forwarding and adjust firewall scope; VMnet8 addresses are private to the host's virtual network.

## 7. Name resolution and verification

The two Tomcat `Host` names must resolve to different HTTPS addresses on the **host**. For a local test, add these entries to the host's Windows hosts file as Administrator:

```text
192.168.182.11  portal.protexureaccountants.com
192.168.182.12  portal.protexurelawyers.com
```

This overrides those real domains **on the host PC**, so remove the entries when testing ends. You can avoid editing the hosts file for a command-line test with `curl.exe --resolve`.

Check the listeners inside the VM:

```powershell
Get-NetTCPConnection -State Listen | Where-Object { $_.LocalPort -in 80,443,8080 } | Select-Object LocalAddress,LocalPort
```

Then check from the host:

```powershell
Test-NetConnection 192.168.182.11 -Port 443
Test-NetConnection 192.168.182.12 -Port 443
curl.exe -k --resolve portal.protexureaccountants.com:443:192.168.182.11 https://portal.protexureaccountants.com/AccountantIns/
curl.exe -k --resolve portal.protexurelawyers.com:443:192.168.182.12 https://portal.protexurelawyers.com/LawyersIns/
```

`-k` is only for testing self-signed certificates. Remove it when trusted certificates are installed. With the host entries, the corresponding browser URLs work without `--resolve`. A `404` after the TLS handshake usually means the app is missing or failed to deploy; inspect the Tomcat logs. A database error means the app loaded but its SQL dependency is not ready.

If Tomcat does not start, restore the backed-up `conf/server.xml` through the VM console and restart the service. If the new static network settings fail, remove the extra IPs with `netsh interface ipv4 delete address`, then restore DHCP with `netsh interface ipv4 set address name="Ethernet0" source=dhcp` and restore DNS to DHCP. Remove temporary hosts-file entries on the host when the test is over.

## 8. Tomcat Manager

The default `localhost` host and Manager stay on port 8080. The Manager's `403 Access Denied` from the host is controlled by `webapps/manager/META-INF/context.xml`, not by these portal hosts. If remote Manager access is needed, append `|192\.168\.182\.1` to its `RemoteAddrValve` allow pattern and create a strong-password user with the `manager-gui` role in `conf/tomcat-users.xml`. Keep that access limited to the host.

## Sources

- [Tomcat 8.5 Service and connector configuration](https://tomcat.apache.org/tomcat-8.5-doc/config/service.html)
- [Tomcat 8.5 Context deployment rules](https://tomcat.apache.org/tomcat-8.5-doc/config/context.html)
- [Tomcat 8.5 TLS setup](https://tomcat.apache.org/tomcat-8.5-doc/ssl-howto.html)
- [Tomcat 8.5 JNDI resources](https://tomcat.apache.org/tomcat-8.5-doc/jndi-resources-howto.html)
- [VMware Workstation Virtual Network Editor](https://knowledge.broadcom.com/external/article/339371/using-the-virtual-network-editor-in-vmwa.html)
- [Microsoft Windows IP address commands](https://learn.microsoft.com/en-us/windows-server/networking/technologies/netsh/netsh-interface-portproxy)
