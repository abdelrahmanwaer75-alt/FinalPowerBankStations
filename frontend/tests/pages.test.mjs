import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.resolve(
  path.dirname(fileURLToPath(import.meta.url)),
  "..",
);
const read = (rel) =>
  fs.readFileSync(path.join(root, rel), "utf8");

test("App.jsx routes all customer, admin, and redirect paths directly without bindPage", () => {
  const app = read("src/App.jsx");
  for (const route of [
    "/",
    "/map",
    "/login",
    "/register",
    "/verify",
    "/forgot-password",
    "/reset-password",
    "/profile",
    "/rentals",
    "/active-rental",
    "/station",
    "/route",
    "/return",
    "/return-photos",
    "/return-inspection",
    "/return-confirmation",
    "/notifications",
  ]) {
    assert.ok(
      app.includes(`"${route}"`),
      `App.jsx routes ${route}`,
    );
  }
  for (const adminKind of [
    "admin",
    "admin-dashboard",
    "admin-returns",
    "admin-users",
    "admin-audit",
    "admin-maintenance",
    "admin-reports",
    "admin-settings",
  ]) {
    assert.ok(
      app.includes(`"/admin/${adminKind.replace(/^admin-?/, "")}"`) ||
        app.includes(`"/${adminKind}"`),
      `App.jsx routes ${adminKind}`,
    );
  }
  // Every address the site published before still resolves through the legacy table.
  for (const legacy of [
    "/pages/customer/dashboard.html",
    "/pages/customer/active-rental.html",
    "/pages/customer/scan.html",
    "/pages/admin/admin-login.html",
    "/pages/admin/admin-dashboard.html",
  ]) {
    assert.ok(
      app.includes(`"${legacy}"`),
      `App.jsx redirects the old address ${legacy}`,
    );
  }
  assert.match(
    app,
    /Navigate to=\{redirects\[pathname\]\} replace/,
  );
  assert.doesNotMatch(app, /dangerouslySetInnerHTML/);
  assert.doesNotMatch(app, /bindPage/);
});

test("Map, StationDetails, and Route pages import Leaflet and observe container size", () => {
  for (const file of [
    "src/features/station/presentation/pages/MapPage.jsx",
    "src/features/station/presentation/pages/StationDetailsPage.jsx",
    "src/features/station/presentation/pages/RoutePage.jsx",
  ]) {
    const src = read(file);
    assert.match(src, /from "leaflet"/);
    assert.match(src, /leaflet\/dist\/leaflet\.css/);
    assert.match(src, /observeLeafletSize/);
  }
  assert.equal(
    fs.existsSync(
      path.join(root, "public/vendor/leaflet/leaflet.js"),
    ),
    false,
  );
});

test("Auth state is centralized in AppContext and the site stays light-theme only", () => {
  const html = read("index.html");
  const main = read("src/main.jsx");
  const ctx = read("src/shared/context/AppContext.jsx");
  const tokens = read("src/shared/styles/tokens.css");

  // Dark mode was removed by the owner, so the page must not persist or apply a theme choice.
  assert.doesNotMatch(html, /pb_theme/);
  assert.doesNotMatch(tokens, /data-theme="dark"/);
  assert.match(html, /pb_lang/);
  assert.match(main, /<AppProvider>/);
  assert.match(ctx, /onAuthChange/);
});

test("CustomerHeader provides accessible drawer, notifications, and auth controls", () => {
  const header = read(
    "src/features/customer/presentation/components/CustomerHeader.jsx",
  );
  const shell = read("src/shared/styles/site-shell.css");

  assert.match(
    header,
    /aria-controls="customer-navigation"/,
  );
  assert.match(header, /"\/notifications"/);
  assert.match(header, /Sign out/);
  assert.match(header, /Sign in/);
  // The header collapses into the drawer at 1000px so the wider desktop bar never overflows.
  assert.match(shell, /@media \(max-width: 1000px\)/);
  assert.match(shell, /@media \(max-width: 860px\)/);
  assert.match(shell, /\.customer-navigation\.is-open/);
});

test("HomePage uses unified site design system and absolute SPA links", () => {
  const home = read("src/features/station/presentation/pages/HomePage.jsx");
  const homeCss = read("src/shared/styles/home.css");

  assert.match(
    read("src/features/station/domain/useNetworkSummary.js"),
    /api\.stations\.list/,
  );
  assert.match(home, /\/images\/home-hero\.png/);
  assert.match(home, /to="\/map"/);
  assert.match(homeCss, /var\(--color-border\)/);
  assert.match(homeCss, /var\(--color-surface\)/);
  assert.match(homeCss, /var\(--color-primary\)/);
});

test("Customer and Admin pages avoid window.confirm/window.prompt and support return photo review", () => {
  const admin = read(
    "src/features/admin/presentation/pages/AdminManagementPages.jsx",
  );
  const auth = read("src/features/auth/presentation/pages/AuthPages.jsx");
  const ret = read(
    "src/features/returnflow/presentation/pages/ReturnActionPages.jsx",
  );
  const flow = read("src/features/auth/presentation/pages/AuthFlowPages.jsx");

  for (const src of [admin, auth, ret]) {
    assert.doesNotMatch(src, /window\.confirm\(/);
    assert.doesNotMatch(src, /window\.prompt\(/);
  }
  assert.match(admin, /returnImageBlob/);
  assert.match(admin, /ConfirmDialog/);
  assert.match(flow, /useSearchParams/);
  assert.match(
    read("src/features/admin/api/index.js"),
    /returnImageBlob/,
  );
});

test("Customer pages include skip links and explicit button types", () => {
  const files = [
    "src/features/station/presentation/pages/HomePage.jsx",
    "src/features/station/presentation/pages/MapPage.jsx",
    "src/features/station/presentation/pages/StationDetailsPage.jsx",
    "src/features/station/presentation/pages/RoutePage.jsx",
    "src/features/auth/presentation/pages/AuthPages.jsx",
    "src/features/auth/presentation/pages/AuthFlowPages.jsx",
    "src/features/customer/presentation/pages/CustomerAccountPages.jsx",
    "src/features/rental/presentation/pages/ActiveRentalPage.jsx",
    "src/features/returnflow/presentation/pages/ReturnActionPages.jsx",
    "src/features/returnflow/presentation/pages/ReturnPages.jsx",
  ];
  for (const file of files) {
    const src = read(file);
    assert.match(
      src,
      /className="skip-link"/,
      `${file} has skip-link`,
    );
    assert.match(
      src,
      /id="main-content"/,
      `${file} has main-content target`,
    );
    for (const button of src.matchAll(
      /<button\b([^>]*)>/gi,
    )) {
      assert.match(
        button[1],
        /\btype=/i,
        `${file} button declares type`,
      );
    }
  }
});

test("Admin navigation collapses accessibly on small screens and form text avoids focus zoom", () => {
  const admin = read("src/features/admin/presentation/pages/AdminManagementPages.jsx");
  const shell = read("src/features/admin/presentation/styles/admin-shell.css");
  const app = read("src/shared/styles/app.css");

  assert.match(admin, /className="admin-menu-toggle"/);
  assert.match(admin, /aria-expanded=\{mobileNavOpen\}/);
  assert.match(admin, /aria-controls="admin-navigation"/);
  assert.match(shell, /@media \(max-width: 960px\)/);
  assert.match(shell, /\.admin-sidebar nav\.is-open/);
  assert.match(app, /@media \(max-width: 600px\)/);
  assert.match(app, /font-size: 16px/);
});

test("Admin wallet adjustment sends one request per submit", () => {
  const page = read(
    "src/features/admin/presentation/pages/AdminManagementPages.jsx",
  );
  // A double click used to move the balance twice: the guard is a ref, so it
  // is set before the first await and the second click returns immediately.
  assert.match(page, /const adjusting = useRef\(false\)/);
  const submit = page.slice(
    page.indexOf("async function submitAdjust"),
    page.indexOf("const fields = ["),
  );
  assert.match(submit, /if \(adjusting\.current\) return;/);
  assert.ok(
    submit.indexOf("if (adjusting.current) return;") <
      submit.indexOf("api.admin.adjustWallet"),
    "the guard runs before the request",
  );
  assert.match(submit, /adjusting\.current = false;/);
  assert.match(page, /disabled=\{busy \|\| !\(chosenCustomer\?\.id \|\| adjust\.userId\) \|\| !adjust\.amount\}/);
});
