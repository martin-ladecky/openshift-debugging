# Oracle Cloud Infrastructure (OCI) Remote JVM Debugging Demo (Java 25 + Spring Boot 4)

A Java 25 & Spring Boot 4.0.3 guide demonstrating **live remote JVM debugging (JDWP)** on **Oracle Cloud Infrastructure (OCI)**—using either **Oracle Container Engine for Kubernetes (OKE)** or an **OCI Always Free Compute VM**—with IntelliJ IDEA / VS Code.

*(For the Red Hat OpenShift guide, see [`README-OPENSHIFT.md`](README-OPENSHIFT.md).)*

---

## Architecture & How It Works

```text
+-----------------------------+    kubectl port-forward / ssh -L   +-----------------------------------+
|  Local Developer Machine    |       localhost:5005 -> :5005      |  OCI OKE Pod / Compute VM         |
|                             | =================================> |  (Java 25)                        |
|  IntelliJ IDEA / VS Code    |      JDWP (dt_socket, *:5005)      |  Spring Boot App (:8080)          |
|  "Remote JVM Debug (:5005)" |                                    |  JAVA_TOOL_OPTIONS="-agentlib:..."|
+-----------------------------+                                    +-----------------------------------+
```

The JVM automatically reads the `JAVA_TOOL_OPTIONS` environment variable at startup. This allows you to toggle remote debugging on OCI **without changing your `Dockerfile` or rebuilding the image**:

```text
JAVA_TOOL_OPTIONS=-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005
```

---

## 1. Build & Deploy to Oracle Cloud (OCI)

### Option A: Oracle Container Engine for Kubernetes (OKE)

1. **Build and push the image to Oracle Cloud Infrastructure Registry (OCIR)** (or any container registry):
   ```bash
   # Format: <region-key>.ocir.io/<tenancy-namespace>/openshift-debugging:latest
   docker build -t fra.ocir.io/<tenancy-namespace>/openshift-debugging:latest .
   docker push fra.ocir.io/<tenancy-namespace>/openshift-debugging:latest
   ```
2. **Update the image in [`oci/oke-deployment.yaml`](oci/oke-deployment.yaml) and deploy to OKE:**
   ```bash
   kubectl apply -f oci/oke-deployment.yaml
   kubectl rollout status deployment/openshift-debugging
   ```
3. **Tunnel HTTP (`8080`) and JDWP (`5005`) from the OKE pod to your machine:**
   ```bash
   kubectl port-forward deployment/openshift-debugging 8080:8080 5005:5005
   ```
   *(Alternatively, change the `Service` type in [`oci/oke-deployment.yaml`](oci/oke-deployment.yaml) from `ClusterIP` to `LoadBalancer` to expose HTTP via a public OCI Load Balancer while keeping port `5005` tunneled via `kubectl port-forward`).*

---

### Option B: OCI Always Free Compute VM (Ampere A1 ARM64 / AMD Micro)

Unlike 30-day sandboxes that scale pods to zero after inactivity, **OCI Always Free Compute VMs** never expire or idle:

1. **SSH into your OCI Compute VM and run the container:**
   ```bash
   git clone https://github.com/martin-ladecky/openshift-debugging.git
   cd openshift-debugging
   docker build -t openshift-debugging:latest .
   docker run -d --name openshift-debugging \
     -p 8080:8080 -p 127.0.0.1:5005:5005 \
     -e JAVA_TOOL_OPTIONS="-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005" \
     openshift-debugging:latest
   ```
   *(Binding `-p 127.0.0.1:5005:5005` ensures JDWP is only accessible on the VM's loopback interface and is never exposed to the public internet or VCN security lists).*
2. **From your local machine, tunnel ports `5005` and `8080` over SSH:**
   ```bash
   ssh -L 5005:localhost:5005 -L 8080:localhost:8080 opc@<OCI_VM_PUBLIC_IP>
   ```

---

### Option C: Red Hat OpenShift on OCI

Oracle Cloud officially supports running **Red Hat OpenShift Container Platform on OCI**. If your OpenShift cluster runs on OCI Compute, follow the [`README-OPENSHIFT.md`](README-OPENSHIFT.md) instructions verbatim (`oc start-build`, `Route`, and `oc port-forward` work identically).

---

## 2. Verify the Running Container & JDWP Status

With your `kubectl port-forward` or `ssh -L` tunnel active (or using your OCI Load Balancer IP), query `/api/debug/info`:

```bash
APP_URL="http://localhost:8080"
curl -s "$APP_URL/api/debug/info" | jq
```

Example response confirming Java 25 and JDWP active on OCI:

```json
{
  "application": "openshift-debugging",
  "podHostname": "openshift-debugging-6b8d7f9c4-x92lm",
  "javaVersion": "25.0.5+8-LTS",
  "jdwpEnabled": true,
  "jvmArguments": [
    "-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005"
  ]
}
```

---

## 3. Live Demo Walkthrough: Remote Debugging on OCI

### Step 1 — Trigger the Bug on OCI

Call the order quote endpoint for `2` laptops at `$1200` each with a `15%` discount:

```bash
curl -s "$APP_URL/api/orders/quote?item=laptop&quantity=2&unitPrice=1200&discountPercent=15" | jq
```

Notice the bug in the response—`discountPercent` is `15`, `subtotal` is `2400.0`, but `discountAmount` is **`0.0`** and `finalTotal` is still **`2400.0`**!

### Step 2 — Ensure Port `5005` Tunnel Is Active

Make sure either your OKE port-forward or SSH tunnel is running:
- **OKE:** `kubectl port-forward deployment/openshift-debugging 5005:5005`
- **OCI Compute VM:** `ssh -L 5005:localhost:5005 opc@<OCI_VM_PUBLIC_IP>`

### Step 3 — Attach IntelliJ IDEA Debugger

1. Open this project in **IntelliJ IDEA**.
2. Select the preconfigured **`Remote OpenShift Debug (5005)`** run configuration in the top-right dropdown (stored in `.run/Remote OpenShift Debug (5005).run.xml`), which connects to `localhost:5005`.
3. Click **Debug** (🐞). You will see:
   ```text
   Connected to the target VM, address: 'localhost:5005', transport: 'socket'
   ```
4. Open `src/main/java/com/ladecky/openshiftdebugging/service/OrderPricingService.java` and place a breakpoint on:
   ```java
   double discountRatio = discountPercent / 100;
   ```

### Step 4 — Step Through & Fix State In-Flight on OCI

1. Re-run the `curl` request:
   ```bash
   curl -s "$APP_URL/api/orders/quote?item=laptop&quantity=2&unitPrice=1200&discountPercent=15" | jq
   ```
2. Your local IntelliJ IDEA immediately pauses execution inside the OCI container!
3. Step over (`F8`) `double discountRatio = discountPercent / 100;` and show the audience that integer division truncated `15 / 100` to `0.0`.
4. In IntelliJ's **Threads & Variables** pane, right-click `discountRatio` -> **Set Value...** (`F2`), set it to `0.15`, and click **Resume Program** (`F9`).
5. Look at the `curl` output: the response from Oracle Cloud now returns `"discountAmount": 360.0` and `"finalTotal": 2040.0`!

---

## 4. Useful `kubectl` Commands for Toggleable Debugging on OKE

```bash
# Enable JDWP dynamically on any running OKE Deployment (triggers rolling restart)
kubectl set env deployment/openshift-debugging \
  JAVA_TOOL_OPTIONS="-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005"

# Disable JDWP when finished debugging
kubectl set env deployment/openshift-debugging JAVA_TOOL_OPTIONS-

# Debug startup issues by suspending the JVM until the debugger connects (suspend=y)
kubectl set env deployment/openshift-debugging \
  JAVA_TOOL_OPTIONS="-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=*:5005"
```

> **Pro Tip for Live Demos on OKE (Liveness Probes):**
> When a thread is paused at a breakpoint (especially if using `Suspend All` threads mode in IntelliJ), Kubernetes liveness probes can time out and restart the pod mid-debug!
> - In IntelliJ, right-click the breakpoint dot and set **Suspend: Thread** (instead of **All**) so `/actuator/health/liveness` threads keep responding while your request thread is paused.
