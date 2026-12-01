# OpenShift Remote JVM Debugging Demo (Java 25 + Spring Boot 4)

A Java 25 & Spring Boot 4.0.3 application designed to demonstrate **live remote JVM debugging (JDWP)** on Red Hat OpenShift using `oc port-forward` and IntelliJ IDEA / VS Code.

*(For the primary Oracle Cloud Infrastructure (OCI) guide, see [`README.md`](README.md).)*

---

## Architecture & How It Works

```
+-----------------------------+          oc port-forward           +-----------------------------------+
|  Local Developer Machine    |       localhost:5005 -> :5005      |  OpenShift Pod (Java 25)          |
|                             | =================================> |                                   |
|  IntelliJ IDEA / VS Code    |      JDWP (dt_socket, *:5005)      |  Spring Boot App (:8080)          |
|  "Remote JVM Debug (:5005)" |                                    |  JAVA_TOOL_OPTIONS="-agentlib:..."|
+-----------------------------+                                    +-----------------------------------+
```

The JVM automatically reads the `JAVA_TOOL_OPTIONS` environment variable at startup. This allows you to toggle remote debugging in OpenShift **without changing your `Dockerfile` or rebuilding the image**:

```text
JAVA_TOOL_OPTIONS=-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005
```

---

## 1. Build & Deploy to OpenShift

### Option A: Build & Push Container Image (Podman / Docker)

```bash
# 1. Build and push the image to your registry (e.g., Quay.io)
podman build -t quay.io/martin-ladecky/openshift-debugging:latest .
podman push quay.io/martin-ladecky/openshift-debugging:latest

# 2. Log in to OpenShift and create a project
oc new-project openshift-debugging-demo

# 3. Deploy the Deployment, Service, and Route
oc apply -f openshift/
```

### Option B: Build Directly in OpenShift (Binary Build)

If you don't want to push to an external registry during a demo, you can build directly in the OpenShift cluster:

```bash
oc new-project openshift-debugging-demo
oc new-build --name=openshift-debugging --binary --strategy=docker
oc start-build openshift-debugging --from-dir=. --follow

# Point the deployment to the internal ImageStream
oc set image deployment/openshift-debugging \
  openshift-debugging=image-registry.openshift-image-registry.svc:5000/openshift-debugging-demo/openshift-debugging:latest
```

---

## 2. Verify the Running Pod & JDWP Status

Get the public OpenShift Route URL and query `/api/debug/info`:

```bash
ROUTE_URL="https://$(oc get route openshift-debugging -o jsonpath='{.spec.host}')"
curl -s "$ROUTE_URL/api/debug/info" | jq
```

Example response confirming Java 25 and JDWP active in the pod:

```json
{
  "application": "openshift-debugging",
  "podHostname": "openshift-debugging-6b8d7f9c4-x92lm",
  "javaVersion": "25",
  "jdwpEnabled": true,
  "jvmArguments": [
    "-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005"
  ]
}
```

---

## 3. Live Demo Walkthrough: Remote Debugging on OpenShift

### Step 1 — Trigger the Bug in Production/OpenShift

Call the order quote endpoint for `2` laptops at `$1200` each with a `15%` discount:

```bash
curl -s "$ROUTE_URL/api/orders/quote?item=laptop&quantity=2&unitPrice=1200&discountPercent=15" | jq
```

Notice the bug in the response—`discountPercent` is `15`, `subtotal` is `2400.0`, but `discountAmount` is **`0.0`** and `finalTotal` is still **`2400.0`**!

### Step 2 — Forward the JDWP Port (`5005`) from the OpenShift Pod

In a terminal, forward local port `5005` to the pod's port `5005`:

```bash
oc port-forward deployment/openshift-debugging 5005:5005
```

### Step 3 — Attach IntelliJ IDEA Debugger

1. Open this project in **IntelliJ IDEA**.
2. Select the preconfigured **`Remote OpenShift Debug (5005)`** run configuration in the top-right dropdown (stored in `.run/Remote OpenShift Debug (5005).run.xml`), or create a **Remote JVM Debug** configuration pointing to `localhost:5005`.
3. Click **Debug** (🐞). You will see:
   ```text
   Connected to the target VM, address: 'localhost:5005', transport: 'socket'
   ```
4. Open `src/main/java/com/ladecky/openshiftdebugging/service/OrderPricingService.java` and place a breakpoint on:
   ```java
   double discountRatio = discountPercent / 100;
   ```

### Step 4 — Step Through & Fix State In-Flight on the OpenShift Pod

1. Re-run the `curl` request:
   ```bash
   curl -s "$ROUTE_URL/api/orders/quote?item=laptop&quantity=2&unitPrice=1200&discountPercent=15" | jq
   ```
2. Your local IntelliJ IDEA immediately pauses execution inside the OpenShift pod!
3. Step over (`F8`) `double discountRatio = discountPercent / 100;` and show the audience that integer division truncated `15 / 100` to `0.0`.
4. In IntelliJ's **Threads & Variables** pane, right-click `discountRatio` -> **Set Value...** (`F2`), set it to `0.15`, and click **Resume Program** (`F9`).
5. Look at the `curl` output: the response from the OpenShift pod now returns `"discountAmount": 360.0` and `"finalTotal": 2040.0`!

---

## 4. Useful `oc` Commands for Toggleable Debugging

```bash
# Enable JDWP dynamically on any running Deployment (triggers rolling restart)
oc set env deployment/openshift-debugging \
  JAVA_TOOL_OPTIONS="-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005"

# Disable JDWP when finished debugging
oc set env deployment/openshift-debugging JAVA_TOOL_OPTIONS-

# Debug startup issues by suspending the JVM until the debugger connects (suspend=y)
oc set env deployment/openshift-debugging \
  JAVA_TOOL_OPTIONS="-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=*:5005"
```

> **Pro Tip for Live Demos (Liveness Probes):**
> When a thread is paused at a breakpoint (especially if using `Suspend All` threads mode in IntelliJ), liveness probes can time out and cause OpenShift to restart the pod mid-debug!
> - In IntelliJ, right-click the breakpoint dot and set **Suspend: Thread** (instead of **All**) so `/actuator/health/liveness` threads keep responding while your request thread is paused.
> - Or temporarily pause probes on the deployment: `oc set probe deployment/openshift-debugging --liveness --remove`
