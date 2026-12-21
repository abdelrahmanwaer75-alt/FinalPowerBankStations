package com.powerbank.shared.email;
import com.powerbank.feature.station.data.PowerBank;

/**
 * The branded shell for every email the site sends: a header with the product name, a card with the
 * message, an optional large code block, and a quiet footer. Table layout and inline styles only,
 * because that is what mail clients (and Outlook in particular) render reliably.
 */
final public class EmailTemplates {

    private static final String BRAND = "PowerBank Stations";
    private static final String PRIMARY = "#2f6bff";
    private static final String INK = "#101828";
    private static final String MUTED = "#667085";
    private static final String BORDER = "#e4e7ec";
    private static final String SURFACE = "#f7f8fc";

    private EmailTemplates() {}

    public static String code(String title, String intro, String code, String expiryNote) {
        return shell(title, """
                <p style="margin:0 0 18px;font-size:15px;line-height:24px;color:%s;">%s</p>
                <table role="presentation" cellpadding="0" cellspacing="0" width="100%%" style="margin:0 0 18px;">
                  <tr>
                    <td align="center" style="background:%s;border:1px solid %s;border-radius:14px;padding:22px 12px;">
                      <div style="font-family:Consolas,'SF Mono',Menlo,monospace;font-size:34px;letter-spacing:10px;font-weight:700;color:%s;">%s</div>
                      <div style="font-family:Arial,Helvetica,sans-serif;font-size:12px;color:%s;margin-top:8px;">Tap and hold to copy</div>
                    </td>
                  </tr>
                </table>
                <p style="margin:0;font-size:13px;line-height:20px;color:%s;">%s</p>
                """.formatted(MUTED, escape(intro), SURFACE, BORDER, INK, escape(code), MUTED, MUTED, escape(expiryNote)));
    }

    public static String notice(String title, String body) {
        return shell(title, """
                <p style="margin:0;font-size:15px;line-height:24px;color:%s;">%s</p>
                """.formatted(MUTED, escape(body)));
    }

    private static String shell(String title, String content) {
        return """
                <!doctype html>
                <html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                <title>%s</title></head>
                <body style="margin:0;padding:0;background:%s;">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:%s;padding:28px 12px;">
                    <tr><td align="center">
                      <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:520px;background:#ffffff;border:1px solid %s;border-radius:18px;overflow:hidden;font-family:Arial,Helvetica,sans-serif;">
                        <tr>
                          <td style="background:%s;padding:20px 26px;">
                            <span style="font-family:Arial,Helvetica,sans-serif;font-size:17px;font-weight:700;color:#ffffff;letter-spacing:0.2px;">%s</span>
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:26px;">
                            <h1 style="margin:0 0 14px;font-family:Arial,Helvetica,sans-serif;font-size:21px;line-height:28px;color:%s;">%s</h1>
                            %s
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:16px 26px 22px;border-top:1px solid %s;">
                            <p style="margin:0;font-size:12px;line-height:18px;color:%s;">
                              %s &middot; This is an automated message, replies are not read.
                            </p>
                          </td>
                        </tr>
                      </table>
                    </td></tr>
                  </table>
                </body></html>
                """.formatted(escape(title), SURFACE, SURFACE, BORDER, PRIMARY, BRAND, INK, escape(title), content, BORDER, MUTED, BRAND);
    }

    /** Keeps text from breaking the markup; only the characters that matter here. */
    private static String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
