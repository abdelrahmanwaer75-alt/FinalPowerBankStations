package com.powerbank.shared.email;

/**
 * The one shell every email the site sends goes through: the site's own colours and name, an
 * Arabic right-to-left card, a large code block when there is a code, and a quiet footer.
 *
 * Table layout and inline styles only, because that is what mail clients (Outlook in
 * particular) render reliably. Arabic is the default language of the mail, so the direction
 * and the wording of everything the shell itself says are Arabic; a message body that arrives
 * in English still reads correctly inside the card.
 */
final public class EmailTemplates {

    private static final String BRAND_AR = "محطات الباور بانك";
    private static final String BRAND_EN = "PowerBank Stations";
    private static final String PRIMARY = "#2f6bff";
    private static final String PRIMARY_DARK = "#1b4fd8";
    private static final String INK = "#101828";
    private static final String MUTED = "#667085";
    private static final String BORDER = "#e4e7ec";
    private static final String SURFACE = "#f7f8fc";

    private EmailTemplates() {}

    /** The code email: the six digits are the whole point, so they get their own block. */
    public static String code(String title, String intro, String code, String expiryNote) {
        return shell(title, """
                <p style="margin:0 0 18px;font-size:15px;line-height:26px;color:%s;">%s</p>
                <table role="presentation" cellpadding="0" cellspacing="0" width="100%%" style="margin:0 0 18px;">
                  <tr>
                    <td align="center" style="background:%s;border:1px solid %s;border-radius:16px;padding:24px 12px;">
                      <div dir="ltr" style="font-family:Consolas,'SF Mono',Menlo,monospace;font-size:36px;letter-spacing:12px;font-weight:700;color:%s;">%s</div>
                      <div style="font-family:Arial,Helvetica,sans-serif;font-size:12px;color:%s;margin-top:10px;">اضغط مطوّلاً على الكود لتنسخه</div>
                    </td>
                  </tr>
                </table>
                <p style="margin:0;font-size:13px;line-height:22px;color:%s;">%s</p>
                """.formatted(MUTED, escape(intro), SURFACE, BORDER, INK, escape(code), MUTED, MUTED,
                escape(expiryNote)));
    }

    /** Any other message: one paragraph, in the same card. */
    public static String notice(String title, String body) {
        return shell(title, """
                <p style="margin:0;font-size:15px;line-height:26px;color:%s;">%s</p>
                """.formatted(MUTED, escape(body)));
    }

    /**
     * The card itself. The header carries the site's name in Arabic and English, the body is
     * right-to-left, and the footer says what every transactional mail has to say: this is
     * automatic and nobody reads replies.
     */
    private static String shell(String title, String content) {
        return """
                <!doctype html>
                <html lang="ar" dir="rtl"><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width,initial-scale=1">
                <title>%s</title></head>
                <body style="margin:0;padding:0;background:%s;direction:rtl;">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" dir="rtl"
                         style="background:%s;padding:28px 12px;">
                    <tr><td align="center">
                      <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" dir="rtl"
                             style="max-width:520px;background:#ffffff;border:1px solid %s;border-radius:18px;overflow:hidden;font-family:'Segoe UI',Tahoma,Arial,Helvetica,sans-serif;direction:rtl;">
                        <tr>
                          <td style="background:%s;background-image:linear-gradient(135deg,%s 0%%,%s 100%%);padding:22px 26px;">
                            <div style="font-size:18px;font-weight:700;color:#ffffff;">%s</div>
                            <div dir="ltr" style="font-size:11px;letter-spacing:1.4px;color:rgba(255,255,255,0.78);margin-top:4px;text-align:right;">%s</div>
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:26px;">
                            <h1 style="margin:0 0 14px;font-size:20px;line-height:30px;color:%s;">%s</h1>
                            %s
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:16px 26px 22px;border-top:1px solid %s;background:%s;">
                            <p style="margin:0;font-size:12px;line-height:20px;color:%s;">
                              %s &middot; %s<br>
                              هذه رسالة تلقائية، لا تُرسل ردًّا عليها.
                            </p>
                          </td>
                        </tr>
                      </table>
                    </td></tr>
                  </table>
                </body></html>
                """.formatted(escape(title), SURFACE, SURFACE, BORDER, PRIMARY, PRIMARY, PRIMARY_DARK,
                BRAND_AR, BRAND_EN, INK, escape(title), content, BORDER, SURFACE, MUTED, BRAND_AR, BRAND_EN);
    }

    /** Keeps text from breaking the markup; only the characters that matter here. */
    private static String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
