package com.ekramy.mahfazti;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.regex.Pattern;

/** يستقبل رسائل SMS الجديدة ويخزّن رسائل البنوك لحد ما التطبيق يفتح ويحللها */
public class SmsReceiver extends BroadcastReceiver {

    static final Object LOCK = new Object();
    private static final String CHANNEL = "tx";

    // فلتر سريع: لازم الرسالة يكون فيها رقم + كلمة مالية
    private static final Pattern MONEY = Pattern.compile(
            "(SAR|ريال|ر\\.س|USD|AED|EUR|مبلغ|المبلغ|بقيمة|Amount|شراء|سحب|سداد|ايداع|إيداع|حوالة|تحويل|استرداد|Purchase|Withdraw|Debit|Credit|Transfer|Refund)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern OTP = Pattern.compile(
            "(رمز التحقق|رمز التفعيل|OTP|verification code|لا تشارك)", Pattern.CASE_INSENSITIVE);

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        SharedPreferences p = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
        if (!p.getBoolean(MainActivity.KEY_AUTO, true)) return;

        SmsMessage[] msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (msgs == null || msgs.length == 0) return;
        StringBuilder body = new StringBuilder();
        String address = msgs[0].getOriginatingAddress();
        long date = msgs[0].getTimestampMillis();
        for (SmsMessage m : msgs) {
            if (m != null && m.getMessageBody() != null) body.append(m.getMessageBody());
        }
        String text = body.toString();
        if (!MONEY.matcher(text).find() || OTP.matcher(text).find() || !text.matches("(?s).*\\d.*")) return;

        synchronized (LOCK) {
            try {
                JSONArray arr = new JSONArray(p.getString(MainActivity.KEY_PENDING, "[]"));
                JSONObject o = new JSONObject();
                o.put("address", address == null ? "" : address);
                o.put("body", text);
                o.put("date", date > 0 ? date : System.currentTimeMillis());
                arr.put(o);
                p.edit().putString(MainActivity.KEY_PENDING, arr.toString()).apply();
            } catch (Exception e) {
                return;
            }
        }
        MainActivity.notifyNewSms();
        if (MainActivity.current == null) showNotification(context, text);
    }

    private void showNotification(Context ctx, String text) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "العمليات الجديدة", NotificationManager.IMPORTANCE_DEFAULT);
                nm.createNotificationChannel(ch);
            }
            Intent open = new Intent(ctx, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            String preview = text.replace('\n', ' ');
            if (preview.length() > 90) preview = preview.substring(0, 90) + "…";
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(ctx, CHANNEL) : new Notification.Builder(ctx);
            b.setSmallIcon(R.drawable.ic_notify)
                    .setContentTitle("محفظتي: تم تسجيل عملية جديدة")
                    .setContentText(preview)
                    .setStyle(new Notification.BigTextStyle().bigText(preview))
                    .setColor(0xFF7137A8)
                    .setContentIntent(pi)
                    .setAutoCancel(true);
            nm.notify((int) (System.currentTimeMillis() % 100000), b.build());
        } catch (Exception e) {
            // ignore
        }
    }
}
