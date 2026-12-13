package dev.alllexey.itmowidgets.feature.web.domain

/**
 * The scripts the app's browser adds to pages of the listed sites (ADR 0044). They are part of the app, never
 * downloaded; each runs only on the hosts it names, talks to no app code (there is no JavaScript bridge) and sends
 * nothing anywhere. A script that finds nothing to do does nothing, so a site's redesign costs a tap, not a broken page.
 */
object ItmoWebScripts {

    /** A script for the pages of [hosts]; the platform adds it before the page's own scripts run. */
    data class PageScript(val name: String, val hosts: Set<String>, val source: String) {
        /** The `https://host` origins of [hosts], the allowlist Android's `addDocumentStartJavaScript` takes. */
        val origins: Set<String> get() = hosts.mapTo(linkedSetOf()) { "https://$it" }
    }

    /**
     * Presses the site's own ITMO.ID sign-in once per page and tab: the phone's ITMO.ID session then signs in without
     * a password. A sign-in that comes back to a page already pressed is not pressed again (`sessionStorage`, by
     * path), so a failing sign-in or the user's sign-out never loops.
     */
    val autoSignIn: List<PageScript> = listOf(
        PageScript(
            name = "auto-sign-in-bars",
            hosts = setOf("bars.itmo.ru"),
            // The landing page's only button: «Войти через ITMO ID».
            source = pressOnce(
                """
                var all = document.querySelectorAll('button, a');
                for (var i = 0; i < all.length; i++) {
                  if (/Войти\s+через\s+ITMO\s*\.?\s*ID/i.test(all[i].textContent || '')) return all[i];
                }
                return null;
                """,
            ),
        ),
        PageScript(
            name = "auto-sign-in-physics",
            hosts = setOf("study.physics.itmo.ru"),
            // Moodle marks a guest's page `notloggedin`. The login page has the ITMO.ID button (the OAuth 2 link); the
            // front page only «Вход», which leads there.
            source = pressOnce(
                """
                if (!document.body || !document.body.classList.contains('notloggedin')) return null;
                return document.querySelector('a[href*="/auth/oauth2/login.php"]')
                  || document.querySelector('a[href*="/login/index.php"]');
                """,
            ),
        ),
    )

    /**
     * Lays the page out as on a computer for «Версия для ПК»: a site that asks for the phone's width
     * (`width=device-width`) gets a 1280 px wide page instead, as a desktop browser's desktop mode does. The tag is
     * changed as the parser adds it, before the page's own scripts measure the window.
     */
    fun desktopViewport(hosts: Set<String>): PageScript = PageScript(
        name = "desktop-viewport",
        hosts = hosts,
        source = onHosts(
            hosts,
            """
            function isViewport(node) {
              return node.nodeName === 'META' && (node.getAttribute('name') || '').toLowerCase() === 'viewport';
            }
            function widen(meta) {
              if (meta.getAttribute('content') !== '$DESKTOP_VIEWPORT') meta.setAttribute('content', '$DESKTOP_VIEWPORT');
            }
            var found = false;
            var observer = new MutationObserver(function (changes) {
              changes.forEach(function (change) {
                change.addedNodes.forEach(function (node) { if (isViewport(node)) { found = true; widen(node); } });
              });
            });
            observer.observe(document, { childList: true, subtree: true });
            document.addEventListener('DOMContentLoaded', function () {
              observer.disconnect();
              var meta = document.querySelector('meta[name="viewport"]');
              if (meta) { widen(meta); return; }
              if (found || !document.head) return;
              meta = document.createElement('meta');
              meta.setAttribute('name', 'viewport');
              widen(meta);
              document.head.appendChild(meta);
            });
            """,
        ),
    )

    const val DESKTOP_VIEWPORT = "width=1280"

    /** [find] returns the element to press or null; it is looked for as the page builds, for at most 15 s. */
    private fun pressOnce(find: String): String =
        """
        (function () {
          var key = 'itmoWidgets.autoSignIn:' + location.pathname;
          try { if (sessionStorage.getItem(key)) return; } catch (e) { return; }
          function find() {
            ${find.trimIndent().replace("\n", "\n            ")}
          }
          function attempt() {
            var target = find();
            if (!target) return false;
            sessionStorage.setItem(key, '1');
            target.click();
            return true;
          }
          function watch() {
            if (attempt()) return;
            var observer = new MutationObserver(function () { if (attempt()) observer.disconnect(); });
            observer.observe(document.documentElement, { childList: true, subtree: true });
            setTimeout(function () { observer.disconnect(); }, 15000);
          }
          if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', watch);
          else watch();
        })();
        """.trimIndent()

    /**
     * [body] runs only when the page is on one of [hosts]. Android adds a script for its origins alone; iOS adds
     * every script to every page, so the check is in the script itself.
     */
    private fun onHosts(hosts: Set<String>, body: String): String =
        """
        (function () {
          if (${hosts.joinToString(", ", "[", "]") { "'$it'" }}.indexOf(location.host) < 0) return;
          ${body.trimIndent().replace("\n", "\n          ")}
        })();
        """.trimIndent()

    /** [script] guarded by its own hosts, for a platform that cannot limit a script to origins (iOS). */
    fun guarded(script: PageScript): String = onHosts(script.hosts, script.source)
}
