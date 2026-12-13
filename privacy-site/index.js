const PAGE = `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>GeoProof — Privacy Policy</title>
<meta name="description" content="How GeoProof, the GPS map camera for Android, handles location, camera and photo data.">
<style>
  :root {
    --carbon: #0e1013;
    --panel: #15191e;
    --steel: #8d97a3;
    --frost: #f4f7fa;
    --amber: #ffb300;
    --coral: #ff6b5c;
    --hairline: #2a3038;
  }
  * { box-sizing: border-box; }
  html { scroll-behavior: smooth; }
  body {
    margin: 0;
    background: var(--carbon);
    color: var(--frost);
    font: 16px/1.65 -apple-system, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
    -webkit-font-smoothing: antialiased;
  }
  .wrap { max-width: 760px; margin: 0 auto; padding: 40px 22px 72px; }
  header { border-bottom: 1px solid var(--hairline); padding-bottom: 26px; margin-bottom: 30px; }
  .brand {
    display: flex; align-items: center; gap: 10px;
    font-size: 12px; letter-spacing: 0.22em; text-transform: uppercase; color: var(--amber);
    font-weight: 600;
  }
  .brand::before {
    content: ""; width: 14px; height: 14px; border-radius: 50%;
    border: 2px solid var(--amber); box-shadow: inset 0 0 0 3px var(--carbon);
    background: var(--amber);
  }
  h1 { font-size: 34px; line-height: 1.15; margin: 14px 0 10px; letter-spacing: -0.02em; }
  .dates { color: var(--steel); font-size: 14px; }
  h2 {
    font-size: 20px; margin: 40px 0 12px; letter-spacing: -0.01em;
    padding-top: 8px; border-top: 1px solid var(--hairline);
  }
  h2:first-of-type { border-top: 0; padding-top: 0; }
  h3 { font-size: 16px; margin: 22px 0 6px; color: var(--frost); }
  p, li { color: #d7dee6; }
  p { margin: 0 0 14px; }
  ul { margin: 0 0 16px; padding-left: 22px; }
  li { margin: 0 0 8px; }
  strong { color: var(--frost); }
  a { color: var(--amber); }
  .summary {
    background: var(--panel); border: 1px solid var(--hairline);
    border-left: 3px solid var(--amber); border-radius: 12px;
    padding: 20px 22px; margin: 26px 0 8px;
  }
  .summary ul { margin-bottom: 0; }
  .note {
    background: var(--panel); border: 1px solid var(--hairline);
    border-left: 3px solid var(--coral); border-radius: 12px;
    padding: 16px 20px; margin: 18px 0;
  }
  .note p { margin: 0; font-size: 14.5px; color: #d7dee6; }
  .toc {
    display: flex; flex-wrap: wrap; gap: 8px; margin: 24px 0 4px; padding: 0; list-style: none;
  }
  .toc a {
    display: inline-block; text-decoration: none; font-size: 13px; color: var(--steel);
    border: 1px solid var(--hairline); border-radius: 999px; padding: 6px 12px;
  }
  .toc a:hover { color: var(--frost); border-color: var(--steel); }
  footer {
    margin-top: 56px; padding-top: 22px; border-top: 1px solid var(--hairline);
    color: var(--steel); font-size: 13.5px;
  }
  @media (max-width: 520px) {
    h1 { font-size: 27px; }
    .wrap { padding: 28px 18px 56px; }
  }
</style>
</head>
<body>
<div class="wrap">
  <header>
    <div class="brand">GeoProof · Privacy Policy</div>
    <h1>Your location is stamped into your photo, not sent to us.</h1>
    <div class="dates">Effective 3 December 2026 · Last updated 4 December 2026</div>
  </header>

  <p>
    GeoProof is a GPS map camera for Android. It stamps the place, coordinates,
    altitude, compass heading and time into the photos you take, and saves them to
    your device gallery. This policy explains exactly what the app accesses, how
    that information is used, and what happens to it once a photo is saved. It
    applies to the GeoProof Android app (package
    <strong>com.rkdevstudios.geoproof</strong>) and to the developer who publishes it.
  </p>

  <div class="summary">
    <p><strong>In short</strong></p>
    <ul>
      <li>GeoProof has <strong>no user accounts</strong>. Nothing to sign up for, nothing to sign in to.</li>
      <li>There are <strong>no ads, no analytics and no third-party tracking SDKs</strong>.</li>
      <li>Your photos stay in your device gallery. The developer never receives them and never sells data.</li>
      <li>The only information that leaves your device is the coordinate you are stamping,
        sent to two Google services on your device's behalf: Android's geocoding service for
        the street address, and the Google Static Maps API for the small satellite thumbnail
        on the stamp — see <a href="#sharing">Sharing</a>.</li>
    </ul>
  </div>

  <ul class="toc">
    <li><a href="#data">Information GeoProof uses</a></li>
    <li><a href="#sharing">What leaves your device</a></li>
    <li><a href="#stored">Where your data lives</a></li>
    <li><a href="#choices">Your choices and permissions</a></li>
    <li><a href="#children">Children</a></li>
    <li><a href="#changes">Changes</a></li>
    <li><a href="#contact">Contact</a></li>
  </ul>

  <h2 id="data">1. Information GeoProof uses</h2>

  <h3>Location</h3>
  <p>
    While the camera is open, GeoProof reads your device's location through Android's
    location services. With your permission it asks for high-accuracy (precise) location;
    if you allow only approximate location, Android gives the app a coarse position
    instead and the app labels it <em>APPROXIMATE FIX</em>. The readings used are:
  </p>
  <ul>
    <li>latitude and longitude,</li>
    <li>horizontal accuracy in metres,</li>
    <li>altitude above sea level, when the device reports it,</li>
    <li>compass heading from the device's motion sensors, for the bearing line.</li>
  </ul>
  <p>
    These values are held in memory only while the camera screen is open, so they can
    be drawn on the live card and engraved into the next photo. GeoProof does not
    build a location history, does not store a position in a database or file of its
    own, and does not collect location in the background.
  </p>

  <h3>Photos and the camera</h3>
  <p>
    GeoProof needs the camera to take the photo. The photo you take is composited on
    your device: the stamp is drawn into the image pixels at full resolution, and the
    finished JPEG is written to your gallery through Android's MediaStore under
    <strong>Pictures/GeoProof</strong>. GeoProof does not keep a separate copy and
    does not upload the photo.
  </p>
  <p>
    Photos stamped by GeoProof permanently contain the location, address, altitude,
    heading and timestamp you chose to show. If you share such a photo, the people you
    share it with can see that information in the image itself.
  </p>

  <h3>Address lookup (reverse geocoding)</h3>
  <p>
    To show a street address instead of raw coordinates, GeoProof asks Android's
    built-in geocoding service to translate the coordinate into a place name. The
    lookup is best-effort: when no address is available, the stamp shows
    coordinates only. GeoProof does not attach any account, advertising ID or
    identifier to the lookup, and does not keep the resolved address in storage.
  </p>

  <h3>Satellite map thumbnail</h3>
  <p>
    When a location fix is available, GeoProof asks the Google Static Maps API for a
    small satellite image centred on that coordinate and draws it in the stamp card.
    The request carries the latitude, longitude and the app's API key — no account,
    photo or identifier. A fetched thumbnail is held in memory only, reused while you
    stay within a few metres of the same spot so the service is not called again, and
    discarded when the app closes. If the request fails or the device is offline, the
    card draws a built-in radar graphic instead.
  </p>

  <h3>Device and technical information</h3>
  <p>
    GeoProof uses the current time and the screen configuration to draw the stamp and
    the interface. The camera library may record technical metadata in the JPEG, such
    as capture time and image orientation; GeoProof reads the orientation so the stamp
    is not sideways. GeoProof does not read your contacts, calendar, files, messages,
    microphone, photos already in your gallery, or your device's advertising ID.
  </p>

  <h2 id="sharing">2. What leaves your device</h2>
  <p>
    GeoProof does not operate a server, and the developer never receives your
    location, your photos or your usage data.
  </p>
  <p>
    The app makes two kinds of network request, both to Google services on your
    device's behalf, and both carrying only the coordinate being stamped:
  </p>
  <ul>
    <li><strong>Address lookup</strong> — Android's geocoding service (on most devices a
      Google service) resolves the coordinate into a place name that GeoProof draws on
      the stamp.</li>
    <li><strong>Satellite thumbnail</strong> — the Google Static Maps API returns a small
      satellite image of that coordinate for the stamp card.</li>
  </ul>
  <p>
    As with any web request, the provider also sees the technical details needed to
    answer it, such as your IP address, and processes the request under its own privacy
    policy. GeoProof sends no account, advertising ID, photo or usage data with either
    request, and both happen only while the camera is open and only for the position
    being stamped.
  </p>
  <p>
    Besides that, data leaves your device only when you choose to share or export a
    stamped photo yourself, or when Android's own device backup copies app data if
    you have backup enabled in your device settings. GeoProof keeps no personal data
    in app storage for a backup to copy.
  </p>
  <p>
    GeoProof never sells, rents or trades user data, and never shares data with
    advertisers, data brokers or analytics companies.
  </p>

  <h2 id="stored">3. Where your data lives</h2>
  <ul>
    <li><strong>Stamped photos</strong> live in your device's gallery, in
      <em>Pictures/GeoProof</em>. They stay there until you delete them.</li>
    <li><strong>Live location readings and the satellite thumbnail</strong> exist in
      memory only while the camera screen is open, and disappear when you leave it.</li>
    <li><strong>On Android 9 and older</strong>, GeoProof requests storage write
      access so it can save into the gallery. Newer versions save through MediaStore
      without that permission.</li>
  </ul>
  <p>
    The developer holds no copies of your photos or locations, so there is nothing for
    the developer to retain or delete. To remove your data, delete the photos from your
    gallery; to remove app data, uninstall GeoProof. Deleting a photo removes the
    stamped copy of the location with it.
  </p>

  <h2 id="choices">4. Your choices and permissions</h2>
  <ul>
    <li><strong>Camera</strong> — required to take a photo. Without it GeoProof only
      shows the permission screen.</li>
    <li><strong>Location</strong> — required to stamp the place. You can allow precise
      or approximate location, or deny it entirely. Without location permission the
      stamp falls back to the clock and the template without a position.</li>
    <li><strong>Precision</strong> — with approximate location only, the live card
      shows <em>APPROXIMATE FIX</em> and the stamp carries the accuracy radius, for
      example <em>±2000 m</em>, so a reader can see the position is not exact. You
      can switch to precise at any time in Android Settings → Apps → GeoProof →
      Permissions → Location.</li>
    <li><strong>Internet</strong> — used only for the two Google lookups described in
      <a href="#sharing">What leaves your device</a>. With no connection, the stamp
      shows coordinates and the offline map graphic.</li>
    <li><strong>Revoking access</strong> — you can change or revoke any permission in
      Android settings; the app re-checks when you return to it. GeoProof has no
      access to location or the camera in the background.</li>
  </ul>
  <div class="note">
    <p><strong>Remember:</strong> once a stamped photo is saved, the location is part
      of the image. Revoking location permission later does not remove it from photos
      you already took.</p>
  </div>

  <h2 id="children">5. Children</h2>
  <p>
    GeoProof is a general-purpose camera app and is not directed at children. It does
    not knowingly collect personal information from children, because it does not
    collect personal information at all. If a child uses the app, a stamped photo may
    reveal the place where it was taken, so a parent or guardian should decide whether
    that is appropriate.
  </p>

  <h2>6. Security</h2>
  <p>
    Because GeoProof processes your location and photos on your device and never
    uploads them, they are protected by your device's own security: your screen lock, your app
    permissions and Android's storage sandbox. The developer cannot access your photos
    or your location. Keep your device lock enabled and be careful about where you share
    stamped photos, since they are designed to reveal where they were taken.
  </p>

  <h2>7. International users</h2>
  <p>
    The developer does not transfer your data internationally, because the developer
    receives no data. The Google services described in
    <a href="#sharing">What leaves your device</a> process the coordinate according
    to their own policies and infrastructure. GeoProof does not use geofencing, regional
    restrictions or a login to access this policy.
  </p>

  <h2 id="changes">8. Changes to this policy</h2>
  <p>
    If GeoProof's data practices change, this page will be updated and the date at the
    top will change. Material changes will be described in the app's Play Store release
    notes. Continued use of the app after an update means you accept the updated
    policy. This policy is always available at this URL and from the info button in the
    app's camera screen.
  </p>

  <h2 id="contact">9. Contact</h2>
  <p>
    Questions about this policy or about how GeoProof handles data? Contact the
    developer using the developer contact email shown on the GeoProof listing on Google
    Play. We aim to answer privacy questions within a few business days.
  </p>

  <footer>
    GeoProof · com.rkdevstudios.geoproof · Android GPS map camera.<br>
    This policy applies to the GeoProof app and its Play Store listing.
  </footer>
</div>
</body>
</html>`;

export default {
  async fetch() {
    return new Response(PAGE, {
      headers: {
        "content-type": "text/html; charset=utf-8",
        "cache-control": "public, max-age=300",
      },
    });
  },
};
