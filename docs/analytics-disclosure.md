# Analytics and update requests

This source audit accompanies the wording in [EULA §9.1](../EULA) for maintainer review. Field lists cover
properties set by this repository. SDK defaults and service-side handling, retention and access were
outside the source audit.

## devrig CLI

[DevrigBeacon](../npx-kt/src/main/kotlin/com/jonnyzzz/mcpSteroid/devrig/DevrigBeacon.kt) sends events to
PostHog at `https://us.i.posthog.com`. It sets the event timestamp, `devrig_version` and `devrig_host`.
`devrig_host` is the same random UUID used as the PostHog distinct ID. devrig stores it in
`~/.mcp-steroid/.devrig-user-id`.

| Event | Additional fields |
|---|---|
| `devrig_started` | `mode`, the command's telemetry label. Commands without a label omit the event. |
| `devrig_heartbeat` | Long-running MCP mode, first sent after 30 minutes. |
| `devrig_session_initialized` | `client_name`, `client_version`, `client_protocol_version`, `server_name`, `server_version`, `mcp_protocol_version`. Names and versions declared by the MCP client are client-supplied values. |
| `devrig_exec_code` | `result`, success or error. |
| `devrig_status_score` | `score` (0–100), `context` (feedback). |
| `devrig_self_update_started`, `devrig_self_update_completed`, `devrig_self_update_failed` | `target_version` and, when available, `exit_code`. |

`DEVRIG_TELEMETRY=off` or the JVM property `devrig.beacon.disabled=true` disables initialization, ID creation
and event capture for the process. Installations can set the property through `DEVRIG_JVM_OPTS`. Existing
ID files stay in place.

## Plugin and managed IDEs

[AnalyticsBeacon](../ij-plugin/src/main/kotlin/com/jonnyzzz/mcpSteroid/updates/AnalyticsBeacon.kt) uses the
same PostHog endpoint. It adds a timestamp, `ide_build`, `ide_version`, `ide_product` and
`plugin_version`. It stores its PostHog distinct ID under the application property
`mcp.steroid.analytics.distinct.id`. Project-scoped events add `project`, a UUID stored under the project's
`mcp.steroid.analytics.project.id` property.

| Event | Additional fields |
|---|---|
| `ide_plugin_startup_per_project`, `ide_heartbeat` | Common fields. |
| `ide_mcp_session_initialized` | The six handshake fields listed for devrig above. |
| `ide_exec_code` | `project`, `result` (success or error). |
| `ide_status_score` | `project`, `score` (0–100), `context` (feedback). |
| `ide_devrig_state_at_startup`, `ide_devrig_onboarding_offered`, `ide_devrig_onboarding_action` | `project` where available, `devrig_installed` or `action` (install or website) where applicable. |
| `ide_devrig_install_finished` | `project` where available, `ok`, `exit_code`, `timeout`, `cancelled`, `duration_ms`. |

The IDE registry key `mcp.steroid.analytics.enabled` controls plugin capture and defaults to enabled.
Managed IDEs run the same plugin and use their own registry settings. The CLI's opt-out controls the CLI
alone. MCP session initialization and tool events can occur on both sides of the bridge.

## Website

The [base template](../website/layouts/_default/baseof.html) loads Cloudflare Web Analytics from
`static.cloudflareinsights.com` and the PostHog browser client for `https://us.i.posthog.com`. The
PostHog configuration uses defaults dated `2025-11-30` and `person_profiles: 'identified_only'`. The browser
client may persist its identifier. The website template exposes no project-specific analytics toggle.

## Updates and downloads

- The plugin's [update checker](../ij-plugin/src/main/kotlin/com/jonnyzzz/mcpSteroid/updates/UpdateChecker.kt)
  requests `https://devrig.dev/version.json` with the IDE build in the query and both plugin version and IDE
  build in the User-Agent. Its registry switch is `mcp.steroid.updates.enabled`.
- [devrig's version checker](../npx-kt/src/main/kotlin/com/jonnyzzz/mcpSteroid/devrig/DevrigUpdateChecker.kt)
  requests the same endpoint with a timestamp cache buster and sends the devrig version in the User-Agent.
  [Auto-update](updates-check/devrig-auto-update.md) can fetch the platform installer from `devrig.dev`.
  The installer fetches the devrig ZIP and the platform's runtime from the configured download hosts.
  `DEVRIG_NO_AUTO_UPDATE=1` prevents automatic installation. The passive version notice can still check
  the endpoint.
- IDE provisioning may contact the vendor to resolve and download the selected build. Those requests
  are part of provisioning. The PostHog identifiers are absent from the source-defined version-check requests.

Maintainer review is pending for the EULA wording and the browser SDK's effective capture and consent settings.
