# Tomcat 8.5 HTTPS demo on the VM's existing IP addresses

The VM already has `192.168.182.10`, `.11`, `.12`, and `.128` on `Ethernet0`, with NAT gateway `192.168.182.2`. Keep those addresses. This demo serves Tomcat's existing root page through:

| URL | Keystore |
| --- | --- |
| `http://192.168.182.128/` | HTTP on port 80; no keystore |
| `https://192.168.182.11/` | `accountants-demo.p12` |
| `https://192.168.182.12/` | `lawyers-demo.p12` |

These names label the two demo certificates; there are no DNS names or application deployments in this setup. The two HTTPS connectors use the same port because each binds to a different VM IP. Do **not** install `server.multi-ip.xml` for this demo: that template expects the nine application files and database resources.

## 1. Find Tomcat and keytool inside the VM

Open **PowerShell as Administrator inside the VM**. Set `$TomcatBase` to the directory containing the VM's `conf\server.xml`; change this example path:

```powershell
$TomcatBase = 'C:\Tomcat8'
Test-Path "$TomcatBase\conf\server.xml"
Get-Command keytool.exe
```

The test must return `True`. If Java is not on `PATH`, use `& "$env:JAVA_HOME\bin\keytool.exe"` instead of `keytool.exe` below.

## 2. Create one self-signed keystore for each IP

```powershell
New-Item -ItemType Directory -Force -Path "$TomcatBase\conf\certs" | Out-Null

keytool.exe -genkeypair -alias tomcat -keyalg RSA -keysize 3072 -sigalg SHA256withRSA -validity 365 -storetype PKCS12 -keystore "$TomcatBase\conf\certs\accountants-demo.p12" -dname 'CN=192.168.182.11' -ext 'SAN=IP:192.168.182.11'

keytool.exe -genkeypair -alias tomcat -keyalg RSA -keysize 3072 -sigalg SHA256withRSA -validity 365 -storetype PKCS12 -keystore "$TomcatBase\conf\certs\lawyers-demo.p12" -dname 'CN=192.168.182.12' -ext 'SAN=IP:192.168.182.12'
```

Choose and record a password for each keystore when prompted. Verify that each contains a `PrivateKeyEntry` and the matching IP subject alternative name:

```powershell
keytool.exe -list -v -storetype PKCS12 -keystore "$TomcatBase\conf\certs\accountants-demo.p12"
keytool.exe -list -v -storetype PKCS12 -keystore "$TomcatBase\conf\certs\lawyers-demo.p12"
```

The certificates are self-signed, so browsers will show a trust warning.

## 3. Add two connectors to the working `server.xml`

Back up the VM's current configuration:

```powershell
Copy-Item "$TomcatBase\conf\server.xml" "$TomcatBase\conf\server.xml.before-demo"
```

In `$TomcatBase\conf\server.xml`, ensure there is exactly one active HTTP connector on port 80. It should have no `address` attribute, so `localhost` inside the VM and the VM's IP addresses can use it:

```xml
<Connector port="80" protocol="HTTP/1.1" connectionTimeout="20000" />
```

Replace an existing port 8080 connector with this line, or correct an existing port 80 connector; do not leave a duplicate. In particular, remove the old `address="192.168.100.118"`, which is not an IP on this VM. Keep the `localhost` host.

Paste the following two HTTPS connectors **inside `<Service name="Catalina">`, after the HTTP connector and before `<Engine ...>`**. Replace the password placeholders with the passwords chosen above. For this demo, choose passwords without XML special characters (`&`, `<`, `>`, `"`, `'`) or XML-escape them correctly.

```xml
<Connector address="192.168.182.11" port="443"
           protocol="org.apache.coyote.http11.Http11NioProtocol"
           SSLEnabled="true" scheme="https" secure="true">
  <SSLHostConfig protocols="TLSv1.2">
    <Certificate certificateKeystoreFile="conf/certs/accountants-demo.p12"
                 certificateKeystorePassword="REPLACE_WITH_11_PASSWORD"
                 certificateKeystoreType="PKCS12" />
  </SSLHostConfig>
</Connector>

<Connector address="192.168.182.12" port="443"
           protocol="org.apache.coyote.http11.Http11NioProtocol"
           SSLEnabled="true" scheme="https" secure="true">
  <SSLHostConfig protocols="TLSv1.2">
    <Certificate certificateKeystoreFile="conf/certs/lawyers-demo.p12"
                 certificateKeystorePassword="REPLACE_WITH_12_PASSWORD"
                 certificateKeystoreType="PKCS12" />
  </SSLHostConfig>
</Connector>
```

Tomcat resolves these relative keystore paths against its base directory. The Tomcat service account must be able to read the `.p12` files. Limit read access to `server.xml` because it contains the passwords.

## 4. Restart and test

Before restarting, verify port 80 is free in the VM: `Get-NetTCPConnection -LocalPort 80 -State Listen -ErrorAction SilentlyContinue`. If another process owns it, stop or reconfigure that process first. Restart the Tomcat Windows service in `services.msc`. Check that it listens on port 80 and **both** `192.168.182.11:443` and `192.168.182.12:443`:

```powershell
Get-NetTCPConnection -State Listen -LocalPort 80,443 | Select-Object LocalAddress,LocalPort,OwningProcess
curl.exe http://localhost/
curl.exe -k https://192.168.182.11/
curl.exe -k https://192.168.182.12/
```

Run the following in **PowerShell**, not Command Prompt (`cmd.exe`), inside the VM to allow the VMware host adapter through the VM's Windows firewall:

```powershell
New-NetFirewallRule -DisplayName 'Tomcat demo HTTPS from VMware host' -Direction Inbound -Action Allow -Protocol TCP -LocalAddress 192.168.182.11,192.168.182.12 -LocalPort 443 -RemoteAddress 192.168.182.1
New-NetFirewallRule -DisplayName 'Tomcat demo HTTP from VMware host' -Direction Inbound -Action Allow -Protocol TCP -LocalAddress 192.168.182.128 -LocalPort 80 -RemoteAddress 192.168.182.1
```

From the **host** PC:

```powershell
Test-NetConnection 192.168.182.128 -Port 80
Test-NetConnection 192.168.182.11 -Port 443
Test-NetConnection 192.168.182.12 -Port 443
curl.exe http://192.168.182.128/
curl.exe -k https://192.168.182.11/
curl.exe -k https://192.168.182.12/
```

Both HTTPS URLs should show the existing Tomcat root page. `-k` bypasses certificate validation **only for this test**. The screenshot shows that `New-NetFirewallRule` was previously typed in Command Prompt, where it cannot run; open PowerShell for that command.

If Tomcat fails to start, inspect the latest files under `$TomcatBase\logs` for an XML, password, keystore, or port-binding error. Restore the backup with `Copy-Item "$TomcatBase\conf\server.xml.before-demo" "$TomcatBase\conf\server.xml" -Force` and restart the service.

## How this relates to the attached configuration

The attached `server.xml` has two production HTTPS connectors, each bound to a distinct IP on port 443. This demo uses the same connector pattern with the VM's `.11` and `.12` addresses and self-signed certificates for those IPs. The original host names, nine application contexts, database resources, port 80 connector, and AJP connector are not needed to demonstrate that Tomcat can start and serve HTTPS from both IPs.

References: [Tomcat 8.5 HTTP Connector and SSLHostConfig](https://tomcat.apache.org/tomcat-8.5-doc/config/http.html), [Tomcat 8.5 SSL/TLS guide](https://tomcat.apache.org/tomcat-8.5-doc/ssl-howto.html).
