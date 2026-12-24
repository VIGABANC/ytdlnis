package com.mediasaver.app.util

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.preference.PreferenceManager
import com.mediasaver.app.receiver.CancelScheduleAlarmReceiver
import com.mediasaver.app.receiver.ScheduleAlarmReceiver
import java.util.Calendar

class AlarmScheduler(private val context: Context) {

    private val preferences = PreferenceManager.getDefaultSharedPreferences(context)
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager


    fun scheduleAt(at: Long) {
        alarmManager?.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            at,
            PendingIntent.getBroadcast(
                context,
                1,
                Intent(context, ScheduleAlarmReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
    }


    @SuppressLint("ScheduleExactAlarm")
    fun schedule() {
        cancel()

        //schedule starting alarm
        val (startingHour, startingMinute) = readTime("schedule_start", 0 to 0)
        val sTime = Calendar.getInstance()
        sTime.set(Calendar.HOUR_OF_DAY, startingHour)
        sTime.set(Calendar.MINUTE, startingMinute)
        sTime.set(Calendar.SECOND, 0)
        sTime.set(Calendar.MILLISECOND, 0)
        val time = calculateNextTime(sTime)

        //schedule starting work
        alarmManager?.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            time.timeInMillis,
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, ScheduleAlarmReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )

        //schedule closing work
        val (endingHour, endingMinute) = readTime("schedule_end", 5 to 0)
        val eTime = Calendar.getInstance()
        eTime.set(Calendar.HOUR_OF_DAY, endingHour)
        eTime.set(Calendar.MINUTE, endingMinute)
        eTime.set(Calendar.SECOND, 0)
        eTime.set(Calendar.MILLISECOND, 0)
        val calendar = calculateNextTime(eTime)

        alarmManager?.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            calendar.timeInMillis,
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, CancelScheduleAlarmReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
    }

    fun cancel() {
        val intent = Intent(context, ScheduleAlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(context, 0, intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)


        val cancelIntent = Intent(context, CancelScheduleAlarmReceiver::class.java)
        val cancelPendingIntent = PendingIntent.getBroadcast(context, 0, cancelIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)

        pendingIntent?.let { alarmManager?.cancel(it) }
        cancelPendingIntent?.let { alarmManager?.cancel(it) }
    }

    private fun calculateNextTime(c: Calendar) : Calendar {
        val calendar = Calendar.getInstance()
        if (c.get(Calendar.HOUR_OF_DAY) < calendar.get(Calendar.HOUR_OF_DAY)){
            c.add(Calendar.DATE, 1)
        }else if (
            c.get(Calendar.HOUR_OF_DAY) == calendar.get(Calendar.HOUR_OF_DAY) &&
            c.get(Calendar.MINUTE) < calendar.get(Calendar.MINUTE)
            ){
            c.add(Calendar.DATE, 1)
        }
        return c
    }

    fun isDuringTheScheduledTime(): Boolean{
        val now = Calendar.getInstance()
        val currentHour = now.get(Calendar.HOUR_OF_DAY)
        val currentMinute = now.get(Calendar.MINUTE)

        return PreferenceParsing.isWithinSchedule(
            currentHour to currentMinute,
            readTime("schedule_start", 0 to 0),
            readTime("schedule_end", 5 to 0)
        )
    }

    private fun readTime(key: String, fallback: Pair<Int, Int>): Pair<Int, Int> =
        PreferenceParsing.clockTime(runCatching { preferences.getString(key, null) }.getOrNull(), fallback)

    fun canSchedule() : Boolean {
        return if (Build.VERSION.SDK_INT >= 31){
            alarmManager?.canScheduleExactAlarms() == true
        }else {
            false
        }
    }
}
