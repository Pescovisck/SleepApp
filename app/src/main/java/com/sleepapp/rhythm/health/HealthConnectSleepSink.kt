package com.sleepapp.rhythm.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import com.sleepapp.rhythm.domain.SleepSession

class HealthConnectSleepSink(private val context: Context) : SleepSink {
    private val client: HealthConnectClient get() = HealthConnectClient.getOrCreate(context)

    override suspend fun hasPermission(): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE &&
            client.permissionController.getGrantedPermissions().containsAll(PERMISSIONS)

    override suspend fun write(s: SleepSession) {
        // A rising clientRecordVersion makes Health Connect replace the earlier record for this id.
        val version = System.currentTimeMillis()
        val metadata = when (s.source) {
            SleepSession.Source.AUTO ->
                Metadata.autoRecorded(Device(type = Device.TYPE_PHONE), s.id, version)
            else -> Metadata.manualEntry(s.id, version)
        }
        client.insertRecords(
            listOf(
                SleepSessionRecord(
                    startTime = s.start, startZoneOffset = null,
                    endTime = s.end, endZoneOffset = null,
                    metadata = metadata,
                ),
            ),
        )
    }

    override suspend fun delete(id: String) {
        client.deleteRecords(SleepSessionRecord::class, emptyList(), listOf(id))
    }

    companion object {
        val PERMISSIONS = setOf(HealthPermission.getWritePermission(SleepSessionRecord::class))
    }
}
