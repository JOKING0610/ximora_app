package com.joking.jstudio_app.agent.tools

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import android.provider.Telephony
import android.telephony.SmsManager
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.joking.jstudio_app.agent.Tool
import com.joking.jstudio_app.agent.ToolContext
import com.joking.jstudio_app.util.ToolPermissionBridge
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject


class ContactsTool : Tool {

    override val name: String = "contacts"

    override val description: String =
        "查询或管理联系人。action=search/list/get/create/update/delete（默认 search）；" +
            "query 按姓名或号码搜索，limit 默认20（1-50）；create 用 name/phone/email，" +
            "update/delete 需 contact_id。读需 READ_CONTACTS，写需 WRITE_CONTACTS；缺权限时会提示让用户授予。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            commActionField(listOf("search", "list", "get", "create", "update", "delete"), "search")
            putJsonObject("query") { put("type", "string"); put("description", "姓名或号码关键词（search 用）") }
            putJsonObject("limit") {
                put("type", "integer")
                put("description", "返回条数，默认 20，范围 1-50")
                put("minimum", 1)
                put("maximum", 50)
            }
            putJsonObject("contact_id") { put("type", "string"); put("description", "联系人 ID（get/update/delete 必填）") }
            putJsonObject("name") { put("type", "string"); put("description", "联系人姓名（create/update）") }
            putJsonObject("phone") { put("type", "string"); put("description", "电话号码（create/update）") }
            putJsonObject("email") { put("type", "string"); put("description", "邮箱（create/update）") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val action = commAction(args, setOf("search", "list", "get", "create", "update", "delete"), "search")
        return when (action) {
            "get" -> getContact(ctx, args)
            "create" -> createContact(ctx, args)
            "update" -> updateContact(ctx, args)
            "delete" -> deleteContact(ctx, args)
            else -> searchContacts(ctx, args)
        }
    }

    private suspend fun searchContacts(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!commHasPermission(ctx, Manifest.permission.READ_CONTACTS)) {
            return commPermissionHint(Manifest.permission.READ_CONTACTS)
        }
        val query = commArgString(args, "query")
        val limit = (commArgInt(args, "limit") ?: 20).coerceIn(1, 50)
        val projection = arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER)
        val selection = if (query == null) {
            null
        } else {
            "${Phone.DISPLAY_NAME} LIKE ? OR ${Phone.NUMBER} LIKE ?"
        }
        val selectionArgs = if (query == null) null else arrayOf("%$query%", "%$query%")
        val rows = ArrayList<String>()
        try {
            ctx.appContext.contentResolver.query(
                Phone.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${Phone.DISPLAY_NAME} ASC",
            )?.use { cursor ->
                while (cursor.moveToNext() && rows.size < limit) {
                    val id = cursor.commLong(Phone.CONTACT_ID)
                    val name = cursor.commValue(Phone.DISPLAY_NAME)?.takeIf { it.isNotBlank() }
                        ?: "(未命名)"
                    val number = cursor.commValue(Phone.NUMBER).orEmpty()
                    rows += "contact_id=$id  name=$name  phone=$number"
                }
            }
        } catch (e: SecurityException) {
            return commPermissionHint(Manifest.permission.READ_CONTACTS)
        } catch (e: Exception) {
            return "查询联系人失败：${e.message ?: e.javaClass.simpleName}"
        }
        if (rows.isEmpty()) {
            return if (query == null) "联系人列表为空。" else "没有找到与「$query」匹配的联系人。"
        }
        return "联系人（最多 $limit 条）：\n" + rows.joinToString("\n")
    }

    private suspend fun getContact(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!commHasPermission(ctx, Manifest.permission.READ_CONTACTS)) {
            return commPermissionHint(Manifest.permission.READ_CONTACTS)
        }
        val id = commArgString(args, "contact_id")?.toLongOrNull()
            ?: return "请提供有效的 contact_id（数字）。"
        val resolver = ctx.appContext.contentResolver
        val idArg = arrayOf(id.toString())
        var found = false
        var name: String? = null
        val phones = ArrayList<String>()
        val emails = ArrayList<String>()
        try {
            resolver.query(
                Contacts.CONTENT_URI,
                arrayOf(Contacts._ID, Contacts.DISPLAY_NAME),
                "${Contacts._ID}=?",
                idArg,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    found = true
                    name = cursor.commValue(Contacts.DISPLAY_NAME)
                }
            }
            if (!found) return "没有找到 contact_id=$id 的联系人。"
            resolver.query(
                Phone.CONTENT_URI,
                arrayOf(Phone.NUMBER),
                "${Phone.CONTACT_ID}=?",
                idArg,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    cursor.commValue(Phone.NUMBER)?.takeIf { it.isNotBlank() }?.let { phones.add(it) }
                }
            }
            resolver.query(
                Email.CONTENT_URI,
                arrayOf(Email.ADDRESS),
                "${Email.CONTACT_ID}=?",
                idArg,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    cursor.commValue(Email.ADDRESS)?.takeIf { it.isNotBlank() }?.let { emails.add(it) }
                }
            }
        } catch (e: SecurityException) {
            return commPermissionHint(Manifest.permission.READ_CONTACTS)
        } catch (e: Exception) {
            return "读取联系人失败：${e.message ?: e.javaClass.simpleName}"
        }
        return buildString {
            append("联系人 contact_id=$id\n")
            append("姓名: ${name?.takeIf { it.isNotBlank() } ?: "(未命名)"}\n")
            append("电话: ${phones.joinToString("、").ifEmpty { "(无)" }}\n")
            append("邮箱: ${emails.joinToString("、").ifEmpty { "(无)" }}")
        }
    }

    private suspend fun createContact(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!commHasPermission(ctx, Manifest.permission.WRITE_CONTACTS)) {
            return commPermissionHint(Manifest.permission.WRITE_CONTACTS)
        }
        val name = commArgString(args, "name")
        val phone = commArgString(args, "phone")
        val email = commArgString(args, "email")
        if (name == null && phone == null && email == null) {
            return "请至少提供 name、phone、email 之一。"
        }
        if (phone != null && !commIsValidPhone(phone)) return "电话号码格式不正确：$phone"
        if (email != null && !commIsValidEmail(email)) return "邮箱格式不正确：$email"

        val resolver = ctx.appContext.contentResolver
        try {
            val rawUri = resolver.insert(
                RawContacts.CONTENT_URI,
                ContentValues().apply {
                    put(RawContacts.ACCOUNT_TYPE, null as String?)
                    put(RawContacts.ACCOUNT_NAME, null as String?)
                },
            ) ?: return "创建联系人失败：系统未返回新记录。"
            val rawId = ContentUris.parseId(rawUri)
            if (name != null) commInsertName(resolver, rawId, name)
            if (phone != null) commInsertPhone(resolver, rawId, phone)
            if (email != null) commInsertEmail(resolver, rawId, email)
            val contactId = commRawContactOwner(resolver, rawId)
            val fields = listOfNotNull(
                name?.let { "name=$it" },
                phone?.let { "phone=$it" },
                email?.let { "email=$it" },
            )
            return "已创建联系人${if (contactId != null) "（contact_id=$contactId）" else ""}：" +
                fields.joinToString("，")
        } catch (e: SecurityException) {
            return commPermissionHint(Manifest.permission.WRITE_CONTACTS)
        } catch (e: Exception) {
            return "创建联系人失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    private suspend fun updateContact(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!commHasPermission(ctx, Manifest.permission.WRITE_CONTACTS)) {
            return commPermissionHint(Manifest.permission.WRITE_CONTACTS)
        }
        val id = commArgString(args, "contact_id")?.toLongOrNull()
            ?: return "请提供有效的 contact_id（数字）。"
        val name = commArgString(args, "name")
        val phone = commArgString(args, "phone")
        val email = commArgString(args, "email")
        if (name == null && phone == null && email == null) {
            return "请至少提供 name、phone、email 之一。"
        }
        if (phone != null && !commIsValidPhone(phone)) return "电话号码格式不正确：$phone"
        if (email != null && !commIsValidEmail(email)) return "邮箱格式不正确：$email"

        val resolver = ctx.appContext.contentResolver
        try {
            if (!commContactExists(resolver, id)) return "没有找到 contact_id=$id 的联系人。"
            val rawId = commRawContactId(resolver, id)
            val changed = ArrayList<String>()

            if (name != null) {
                val rowId = commFirstDataRow(resolver, id, StructuredName.CONTENT_ITEM_TYPE)
                val values = ContentValues().apply {
                    put(StructuredName.DISPLAY_NAME, name)
                    put(StructuredName.GIVEN_NAME, name)
                }
                val updated = rowId?.let {
                    resolver.update(Data.CONTENT_URI, values, "${Data._ID}=?", arrayOf(it.toString()))
                } ?: 0
                if (updated > 0 || (rawId != null && commInsertName(resolver, rawId, name))) {
                    changed += "name=$name"
                }
            }
            if (phone != null) {
                val rowId = commFirstDataRow(resolver, id, Phone.CONTENT_ITEM_TYPE)
                val values = ContentValues().apply { put(Phone.NUMBER, phone) }
                val updated = rowId?.let {
                    resolver.update(Data.CONTENT_URI, values, "${Data._ID}=?", arrayOf(it.toString()))
                } ?: 0
                if (updated > 0 || (rawId != null && commInsertPhone(resolver, rawId, phone))) {
                    changed += "phone=$phone"
                }
            }
            if (email != null) {
                val rowId = commFirstDataRow(resolver, id, Email.CONTENT_ITEM_TYPE)
                val values = ContentValues().apply { put(Email.ADDRESS, email) }
                val updated = rowId?.let {
                    resolver.update(Data.CONTENT_URI, values, "${Data._ID}=?", arrayOf(it.toString()))
                } ?: 0
                if (updated > 0 || (rawId != null && commInsertEmail(resolver, rawId, email))) {
                    changed += "email=$email"
                }
            }
            if (changed.isEmpty()) {
                return "更新失败：联系人没有可写的对应数据行，或系统拒绝修改（可能来自只读账户）。"
            }
            return "已更新联系人 contact_id=$id：${changed.joinToString("，")}"
        } catch (e: SecurityException) {
            return commPermissionHint(Manifest.permission.WRITE_CONTACTS)
        } catch (e: Exception) {
            return "更新联系人失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    private suspend fun deleteContact(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!commHasPermission(ctx, Manifest.permission.WRITE_CONTACTS)) {
            return commPermissionHint(Manifest.permission.WRITE_CONTACTS)
        }
        val id = commArgString(args, "contact_id")?.toLongOrNull()
            ?: return "请提供有效的 contact_id（数字）。"
        return try {
            val deleted = ctx.appContext.contentResolver.delete(
                Contacts.CONTENT_URI,
                "${Contacts._ID}=?",
                arrayOf(id.toString()),
            )
            if (deleted > 0) {
                "已删除联系人 contact_id=$id。"
            } else {
                "删除失败：没有找到该联系人，或该联系人来自只读账户（SIM/企业通讯录）。"
            }
        } catch (e: SecurityException) {
            commPermissionHint(Manifest.permission.WRITE_CONTACTS)
        } catch (e: Exception) {
            "删除联系人失败：${e.message ?: e.javaClass.simpleName}"
        }
    }
}

class SmsTool : Tool {

    override val name: String = "sms"

    override val description: String =
        "查看或发送短信。action=threads 会话列表 / messages 消息列表 / send 发送；" +
            "thread_id 或 address 可限定会话，limit 默认20（1-50）。发送需 address 与 body。" +
            "读取需 READ_SMS，发送需 SEND_SMS；缺权限时会提示让用户授予。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            commActionField(listOf("threads", "messages", "send"), "threads")
            putJsonObject("thread_id") { put("type", "string"); put("description", "会话 ID（messages 用）") }
            putJsonObject("address") { put("type", "string"); put("description", "对方号码（messages/send 用）") }
            putJsonObject("limit") {
                put("type", "integer")
                put("description", "返回条数，默认 20，范围 1-50")
                put("minimum", 1)
                put("maximum", 50)
            }
            putJsonObject("body") { put("type", "string"); put("description", "短信内容（send 必填）") }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val action = commAction(args, setOf("threads", "messages", "send"), "threads")
        return when (action) {
            "messages" -> listMessages(ctx, args)
            "send" -> sendMessage(ctx, args)
            else -> listThreads(ctx, args)
        }
    }

    private suspend fun listThreads(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!commHasPermission(ctx, Manifest.permission.READ_SMS)) {
            return commPermissionHint(Manifest.permission.READ_SMS)
        }
        val limit = (commArgInt(args, "limit") ?: 20).coerceIn(1, 50)
        val projection = arrayOf(
            Telephony.Sms.Conversations.THREAD_ID,
            "msg_count",
            Telephony.Sms.Conversations.SNIPPET,
        )
        val rows = ArrayList<String>()
        try {
            ctx.appContext.contentResolver.query(
                Telephony.Sms.Conversations.CONTENT_URI,
                projection,
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext() && rows.size < limit) {
                    val threadId = cursor.commLong(Telephony.Sms.Conversations.THREAD_ID)
                    val count = cursor.commLong("msg_count")
                    val snippet = cursor.commValue(Telephony.Sms.Conversations.SNIPPET)
                        .orEmpty()
                        .replace(Regex("\\s+"), " ")
                        .take(80)
                    rows += "thread_id=$threadId  条数=$count  摘要=$snippet"
                }
            }
        } catch (e: SecurityException) {
            return commPermissionHint(Manifest.permission.READ_SMS)
        } catch (e: Exception) {
            return "查询短信会话失败：${e.message ?: e.javaClass.simpleName}"
        }
        if (rows.isEmpty()) return "没有短信会话。"
        return "短信会话（最多 $limit 条）：\n" + rows.joinToString("\n")
    }

    private suspend fun listMessages(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!commHasPermission(ctx, Manifest.permission.READ_SMS)) {
            return commPermissionHint(Manifest.permission.READ_SMS)
        }
        val limit = (commArgInt(args, "limit") ?: 20).coerceIn(1, 50)
        val threadId = commArgString(args, "thread_id")?.toLongOrNull()
        val address = commArgString(args, "address")
        val selection: String?
        val selectionArgs: Array<String>?
        when {
            threadId != null -> {
                selection = "${Telephony.Sms.THREAD_ID}=?"
                selectionArgs = arrayOf(threadId.toString())
            }
            address != null -> {
                selection = "${Telephony.Sms.ADDRESS}=?"
                selectionArgs = arrayOf(address)
            }
            else -> {
                selection = null
                selectionArgs = null
            }
        }
        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.BODY,
        )
        val rows = ArrayList<String>()
        try {
            ctx.appContext.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${Telephony.Sms.DATE} DESC",
            )?.use { cursor ->
                while (cursor.moveToNext() && rows.size < limit) {
                    val number = cursor.commValue(Telephony.Sms.ADDRESS) ?: "(未知号码)"
                    val date = cursor.commLong(Telephony.Sms.DATE)
                    val type = cursor.commInt(Telephony.Sms.TYPE)
                    val body = cursor.commValue(Telephony.Sms.BODY)
                        .orEmpty()
                        .replace(Regex("\\s+"), " ")
                        .take(300)
                    rows += "[${commFormatTime(date)}] $number ${commSmsTypeLabel(type)}\n  $body"
                }
            }
        } catch (e: SecurityException) {
            return commPermissionHint(Manifest.permission.READ_SMS)
        } catch (e: Exception) {
            return "查询短信失败：${e.message ?: e.javaClass.simpleName}"
        }
        if (rows.isEmpty()) return "没有找到短信。"
        return "短信（最多 $limit 条）：\n" + rows.joinToString("\n")
    }

    private suspend fun sendMessage(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!commHasPermission(ctx, Manifest.permission.SEND_SMS)) {
            return commPermissionHint(Manifest.permission.SEND_SMS)
        }
        val address = commArgString(args, "address")
            ?: return "请提供收件人号码（address）。"
        if (!commIsValidPhone(address)) return "收件人号码格式不正确：$address"
        val body = commRawStringArg(args, "body")
        if (body.isNullOrBlank()) return "请提供短信内容（body）。"
        val number = commDialable(address)
        return try {
            val manager = SmsManager.getDefault()
            val parts = manager.divideMessage(body)
            if (parts.size <= 1) {
                manager.sendTextMessage(number, null, body, null, null)
            } else {
                manager.sendMultipartTextMessage(number, null, parts, null, null)
            }
            "已提交短信发送到 $number（${parts.size} 段，${body.length} 字）；实际发送结果由系统异步处理。"
        } catch (e: SecurityException) {
            commPermissionHint(Manifest.permission.SEND_SMS)
        } catch (e: Exception) {
            "发送短信失败：${e.message ?: e.javaClass.simpleName}"
        }
    }
}

class CallTool : Tool {

    override val name: String = "call"

    override val description: String =
        "拨号、拨出电话或查询通话记录。action=dial 打开拨号界面 / call 直接拨出 / log 通话记录；" +
            "number 为号码，log 支持 limit（默认20，1-50）与 type=all/incoming/outgoing/missed。" +
            "call 需 CALL_PHONE，log 需 READ_CALL_LOG；缺权限时会提示让用户授予。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            commActionField(listOf("dial", "call", "log"), "dial")
            putJsonObject("number") { put("type", "string"); put("description", "电话号码（dial/call 必填）") }
            putJsonObject("limit") {
                put("type", "integer")
                put("description", "通话记录条数，默认 20，范围 1-50")
                put("minimum", 1)
                put("maximum", 50)
            }
            putJsonObject("type") {
                put("type", "string")
                putJsonArray("enum") {
                    listOf("all", "incoming", "outgoing", "missed").forEach { add(JsonPrimitive(it)) }
                }
                put("description", "通话记录类型，默认 all")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val action = commAction(args, setOf("dial", "call", "log"), "dial")
        return when (action) {
            "call" -> placeCall(ctx, args)
            "log" -> callLog(ctx, args)
            else -> dial(ctx, args)
        }
    }

    private fun dial(ctx: ToolContext, args: Map<String, Any?>): String {
        val number = commArgString(args, "number")
            ?: return "请提供要拨打的号码（number）。"
        if (!commIsValidPhone(number)) return "号码格式不正确：$number"
        val dialNumber = commDialable(number)
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", dialNumber, null)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            ctx.appContext.startActivity(intent)
            "已打开拨号界面：$dialNumber（由用户手动确认拨出）。"
        } catch (e: ActivityNotFoundException) {
            "没有找到可处理拨号的应用。"
        } catch (e: Exception) {
            "打开拨号界面失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    private suspend fun placeCall(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!commHasPermission(ctx, Manifest.permission.CALL_PHONE)) {
            return commPermissionHint(Manifest.permission.CALL_PHONE)
        }
        val number = commArgString(args, "number")
            ?: return "请提供要拨打的号码（number）。"
        if (!commIsValidPhone(number)) return "号码格式不正确：$number"
        val dialNumber = commDialable(number)
        val intent = Intent(Intent.ACTION_CALL, Uri.fromParts("tel", dialNumber, null)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            ctx.appContext.startActivity(intent)
            "已拨出电话：$dialNumber。"
        } catch (e: SecurityException) {
            commPermissionHint(Manifest.permission.CALL_PHONE)
        } catch (e: ActivityNotFoundException) {
            "没有找到可处理拨号的应用。"
        } catch (e: Exception) {
            "拨出电话失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    private suspend fun callLog(ctx: ToolContext, args: Map<String, Any?>): String {
        if (!commHasPermission(ctx, Manifest.permission.READ_CALL_LOG)) {
            return commPermissionHint(Manifest.permission.READ_CALL_LOG)
        }
        val limit = (commArgInt(args, "limit") ?: 20).coerceIn(1, 50)
        val type = commArgString(args, "type")?.lowercase() ?: "all"
        val typeValue = when (type) {
            "incoming" -> CallLog.Calls.INCOMING_TYPE
            "outgoing" -> CallLog.Calls.OUTGOING_TYPE
            "missed" -> CallLog.Calls.MISSED_TYPE
            "all" -> null
            else -> return "type 仅支持 all/incoming/outgoing/missed。"
        }
        val selection = typeValue?.let { "${CallLog.Calls.TYPE}=?" }
        val selectionArgs = typeValue?.let { arrayOf(it.toString()) }
        val projection = arrayOf(
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
        )
        val rows = ArrayList<String>()
        try {
            ctx.appContext.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${CallLog.Calls.DATE} DESC",
            )?.use { cursor ->
                while (cursor.moveToNext() && rows.size < limit) {
                    val number = cursor.commValue(CallLog.Calls.NUMBER) ?: "(未知号码)"
                    val name = cursor.commValue(CallLog.Calls.CACHED_NAME)?.takeIf { it.isNotBlank() }
                    val callType = cursor.commInt(CallLog.Calls.TYPE)
                    val date = cursor.commLong(CallLog.Calls.DATE)
                    val duration = cursor.commLong(CallLog.Calls.DURATION)
                    rows += "[${commFormatTime(date)}] $number" +
                        (if (name != null) "（$name）" else "") +
                        " ${commCallTypeLabel(callType)} 时长=${duration}s"
                }
            }
        } catch (e: SecurityException) {
            return commPermissionHint(Manifest.permission.READ_CALL_LOG)
        } catch (e: Exception) {
            return "查询通话记录失败：${e.message ?: e.javaClass.simpleName}"
        }
        if (rows.isEmpty()) return "没有通话记录。"
        return "通话记录（最多 $limit 条）：\n" + rows.joinToString("\n")
    }
}

class EmailTool : Tool {

    override val name: String = "email"

    override val description: String =
        "打开邮件应用撰写邮件。action=compose；to/cc/bcc 支持字符串或逗号分隔，" +
            "subject 为标题、body 为正文；attachment 可选，为会话工作区内的文件路径。" +
            "无邮件应用或不支持附件时会返回说明。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            commActionField(listOf("compose"), "compose")
            putJsonObject("to") { put("type", "string"); put("description", "收件人，多个用逗号分隔") }
            putJsonObject("cc") { put("type", "string"); put("description", "抄送，多个用逗号分隔") }
            putJsonObject("bcc") { put("type", "string"); put("description", "密送，多个用逗号分隔") }
            putJsonObject("subject") { put("type", "string"); put("description", "邮件标题") }
            putJsonObject("body") { put("type", "string"); put("description", "邮件正文") }
            putJsonObject("attachment") {
                put("type", "string")
                put("description", "附件路径（会话工作区内的相对路径），可选")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val action = commAction(args, setOf("compose"), "compose")
        if (action != "compose") return "email 仅支持 action=compose。"
        return compose(ctx, args)
    }

    private suspend fun compose(ctx: ToolContext, args: Map<String, Any?>): String {
        val to = commAddressList(args["to"])
        val cc = commAddressList(args["cc"])
        val bcc = commAddressList(args["bcc"])
        if (to.isEmpty() && cc.isEmpty() && bcc.isEmpty()) {
            return "请至少提供收件人（to）。"
        }
        val invalid = (to + cc + bcc).filterNot(::commIsValidEmail)
        if (invalid.isNotEmpty()) {
            return "以下邮箱格式不正确：${invalid.joinToString("、")}"
        }
        val subject = commArgString(args, "subject")
        val body = commRawStringArg(args, "body")
        val attachmentPath = commArgString(args, "attachment")

        var attachmentUri: Uri? = null
        var attachmentMime: String? = null
        if (attachmentPath != null) {
            when (val attachment = commResolveAttachment(ctx, attachmentPath)) {
                is CommAttachment.Failure -> return attachment.message
                is CommAttachment.Ok -> {
                    attachmentUri = attachment.uri
                    attachmentMime = attachment.mime
                }
            }
        }

        val intent = if (attachmentUri != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = attachmentMime ?: "*/*"
                putExtra(Intent.EXTRA_STREAM, attachmentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:" + to.joinToString(","))
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (to.isNotEmpty()) intent.putExtra(Intent.EXTRA_EMAIL, to.toTypedArray())
        if (cc.isNotEmpty()) intent.putExtra(Intent.EXTRA_CC, cc.toTypedArray())
        if (bcc.isNotEmpty()) intent.putExtra(Intent.EXTRA_BCC, bcc.toTypedArray())
        subject?.let { intent.putExtra(Intent.EXTRA_SUBJECT, it) }
        body?.let { intent.putExtra(Intent.EXTRA_TEXT, it) }

        if (intent.resolveActivity(ctx.appContext.packageManager) == null) {
            return "没有找到可用的邮件应用：请让用户安装或启用一个邮件应用后重试。"
        }
        return try {
            ctx.appContext.startActivity(intent)
            buildString {
                append("已打开邮件编辑界面：收件人 ${to.joinToString("、")}")
                if (attachmentUri != null) append("，附件 $attachmentPath")
                append("。请用户在邮件应用中确认后发送。")
            }
        } catch (e: ActivityNotFoundException) {
            "没有找到可用的邮件应用：请让用户安装或启用一个邮件应用后重试。"
        } catch (e: Exception) {
            "打开邮件应用失败：${e.message ?: e.javaClass.simpleName}"
        }
    }
}

class MapTool : Tool {

    override val name: String = "map"

    override val description: String =
        "打开地图搜索或导航。action=search/navigate；query 为地点关键词，" +
            "lat/lng 为坐标；travel_mode=driving/walking/transit/bicycling（默认 driving）。" +
            "优先使用本机地图应用，无处理应用时回退到 Google Maps 网页。"

    override val parameters: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            commActionField(listOf("search", "navigate"), "search")
            putJsonObject("query") { put("type", "string"); put("description", "地点名称或地址") }
            putJsonObject("lat") { put("type", "number"); put("description", "纬度（-90~90）") }
            putJsonObject("lng") { put("type", "number"); put("description", "经度（-180~180）") }
            putJsonObject("travel_mode") {
                put("type", "string")
                putJsonArray("enum") {
                    listOf("driving", "walking", "transit", "bicycling").forEach { add(JsonPrimitive(it)) }
                }
                put("description", "出行方式，默认 driving")
            }
        }
    }

    override suspend fun execute(args: Map<String, Any?>, ctx: ToolContext): String {
        val action = commAction(args, setOf("search", "navigate"), "search")
        val mode = commArgString(args, "travel_mode")?.lowercase() ?: "driving"
        if (mode !in COMM_TRAVEL_MODES) {
            return "travel_mode 仅支持 ${COMM_TRAVEL_MODES.joinToString("/")}。"
        }
        val query = commArgString(args, "query")
        val lat = commArgDouble(args, "lat")
        val lng = commArgDouble(args, "lng")
        if ((lat == null) != (lng == null)) return "lat 与 lng 需同时提供。"
        if (lat != null && lat !in -90.0..90.0) return "lat 超出范围（-90~90）。"
        if (lng != null && lng !in -180.0..180.0) return "lng 超出范围（-180~180）。"
        return if (action == "navigate") {
            navigate(ctx, query, lat, lng, mode)
        } else {
            search(ctx, query, lat, lng)
        }
    }

    private fun search(ctx: ToolContext, query: String?, lat: Double?, lng: Double?): String {
        if (query == null && lat == null) return "请提供 query 或 lat/lng。"
        val label = query ?: "$lat,$lng"
        val geoUri = if (lat != null && lng != null) {
            Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode(label)}")
        }
        val started = try {
            ctx.appContext.startActivity(
                Intent(Intent.ACTION_VIEW, geoUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
            true
        } catch (e: Exception) {
            false
        }
        if (started) return "已打开地图搜索：$label"
        val webUrl = "https://www.google.com/maps/search/?api=1&query=${Uri.encode(label)}"
        if (commOpenWeb(ctx, webUrl)) return "已用网页地图搜索：$label（本机没有可用的地图应用）"
        return "没有找到可用的地图应用或浏览器：请让用户安装地图或浏览器后重试。"
    }

    private fun navigate(
        ctx: ToolContext,
        query: String?,
        lat: Double?,
        lng: Double?,
        mode: String,
    ): String {
        if (query == null && lat == null) return "请提供目的地 query 或 lat/lng。"
        val destination = if (lat != null && lng != null) "$lat,$lng" else query!!
        val destinationParam = if (lat != null && lng != null) destination else Uri.encode(destination)
        val navUri = Uri.parse("google.navigation:q=$destinationParam&mode=${commNavMode(mode)}")
        val started = try {
            ctx.appContext.startActivity(
                Intent(Intent.ACTION_VIEW, navUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
            true
        } catch (e: Exception) {
            false
        }
        if (started) return "已打开导航：$destination（$mode）"
        val webUrl = "https://www.google.com/maps/dir/?api=1&destination=${Uri.encode(destination)}" +
            "&travelmode=$mode"
        if (commOpenWeb(ctx, webUrl)) return "已用网页地图导航：$destination（$mode，本机没有可用的地图应用）"
        return "没有找到可用的地图应用或浏览器：请让用户安装地图或浏览器后重试。"
    }
}

object CommunicationTools {
    fun all(): List<Tool> = listOf(ContactsTool(), SmsTool(), CallTool(), EmailTool(), MapTool())
}


private val COMM_TRAVEL_MODES = listOf("driving", "walking", "transit", "bicycling")

private fun JsonObjectBuilder.commActionField(values: List<String>, default: String) {
    putJsonObject("action") {
        put("type", "string")
        putJsonArray("enum") { values.forEach { add(JsonPrimitive(it)) } }
        put("description", "操作，默认 $default")
    }
}

private fun commAction(args: Map<String, Any?>, allowed: Set<String>, default: String): String {
    val value = commArgString(args, "action")?.lowercase() ?: return default
    return if (value in allowed) value else default
}

private fun commArgString(args: Map<String, Any?>, key: String): String? = when (val value = args[key]) {
    is String -> value.trim().takeIf { it.isNotEmpty() }
    is Number, is Boolean -> value.toString()
    else -> null
}

private fun commRawStringArg(args: Map<String, Any?>, key: String): String? = when (val value = args[key]) {
    is String -> value
    is Number, is Boolean -> value.toString()
    else -> null
}

private fun commArgInt(args: Map<String, Any?>, key: String): Int? = when (val value = args[key]) {
    is Number -> value.toInt()
    is String -> value.trim().toIntOrNull()
    is Boolean -> if (value) 1 else 0
    else -> null
}

private fun commArgDouble(args: Map<String, Any?>, key: String): Double? = when (val value = args[key]) {
    is Number -> value.toDouble()
    is String -> value.trim().toDoubleOrNull()
    else -> null
}

private fun commAddressList(value: Any?): List<String> = when (value) {
    null -> emptyList()
    is String -> value.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
    is List<*> -> value.flatMap { commAddressList(it) }
    else -> commAddressList(value.toString())
}

private fun commIsValidPhone(raw: String): Boolean {
    val value = raw.trim()
    if (value.isEmpty()) return false
    if (!value.all { it.isDigit() || it == '+' || it == '-' || it == '(' || it == ')' || it == ' ' }) {
        return false
    }
    return value.count { it.isDigit() } >= 3
}

private fun commDialable(raw: String): String {
    val dialable = raw.filter { it.isDigit() || it == '+' }
    return if (dialable.startsWith("+")) "+" + dialable.drop(1).filter { it.isDigit() } else dialable
}

private fun commIsValidEmail(value: String): Boolean {
    val text = value.trim()
    val at = text.indexOf('@')
    if (at <= 0 || at != text.lastIndexOf('@')) return false
    if (text.any { it.isWhitespace() }) return false
    val domain = text.substring(at + 1)
    if (!domain.contains('.')) return false
    return domain.substringBeforeLast('.').isNotEmpty() &&
        domain.substringAfterLast('.').length >= 2
}

private suspend fun commHasPermission(ctx: ToolContext, permission: String): Boolean {
    if (ContextCompat.checkSelfPermission(ctx.appContext, permission) == PackageManager.PERMISSION_GRANTED) {
        return true
    }
    if (!ToolPermissionBridge.ensure(ctx.appContext, listOf(permission))) return false
    return ContextCompat.checkSelfPermission(ctx.appContext, permission) == PackageManager.PERMISSION_GRANTED
}

private fun commPermissionHint(permission: String): String {
    val label = when (permission) {
        Manifest.permission.READ_CONTACTS -> "读取联系人"
        Manifest.permission.WRITE_CONTACTS -> "写入联系人"
        Manifest.permission.READ_SMS -> "读取短信"
        Manifest.permission.SEND_SMS -> "发送短信"
        Manifest.permission.CALL_PHONE -> "拨打电话"
        Manifest.permission.READ_CALL_LOG -> "读取通话记录"
        else -> permission
    }
    return "缺少权限 $permission（$label）：请让用户在系统设置中授予该权限后重试。"
}

private fun commFormatTime(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))

private fun commSmsTypeLabel(type: Int): String = when (type) {
    Telephony.Sms.MESSAGE_TYPE_INBOX -> "收件"
    Telephony.Sms.MESSAGE_TYPE_SENT -> "已发送"
    Telephony.Sms.MESSAGE_TYPE_DRAFT -> "草稿"
    Telephony.Sms.MESSAGE_TYPE_OUTBOX -> "发件箱"
    Telephony.Sms.MESSAGE_TYPE_FAILED -> "发送失败"
    Telephony.Sms.MESSAGE_TYPE_QUEUED -> "队列中"
    else -> "其他($type)"
}

private fun commCallTypeLabel(type: Int): String = when (type) {
    CallLog.Calls.INCOMING_TYPE -> "呼入"
    CallLog.Calls.OUTGOING_TYPE -> "呼出"
    CallLog.Calls.MISSED_TYPE -> "未接"
    CallLog.Calls.VOICEMAIL_TYPE -> "语音信箱"
    else -> "其他($type)"
}

private fun commNavMode(mode: String): String = when (mode) {
    "walking" -> "w"
    "transit" -> "r"
    "bicycling" -> "b"
    else -> "d"
}

private fun commMimeFromName(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    if (ext.isEmpty()) return "*/*"
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
}

private fun commOpenWeb(ctx: ToolContext, url: String): Boolean = try {
    ctx.appContext.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
    )
    true
} catch (e: Exception) {
    false
}

private sealed class CommAttachment {
    data class Ok(val uri: Uri, val mime: String) : CommAttachment()
    data class Failure(val message: String) : CommAttachment()
}

private suspend fun commResolveAttachment(ctx: ToolContext, rawPath: String): CommAttachment {
    val workspace = AgentWorkspace.dirFor(ctx.appContext, ctx.sessionId)
        ?: return CommAttachment.Failure("附件需要会话工作区：本对话还没有工作区，请提示用户选择或先调用 create_workspace。")
    val resolved = AgentWorkspace.resolveToolPathLenient(workspace, rawPath)
        ?: return CommAttachment.Failure("附件路径「$rawPath」无法落到工作区内：请使用相对路径。")
    val file = resolved.file
    if (!file.isFile) return CommAttachment.Failure("附件不存在或不是文件：${file.absolutePath}")
    val uri = commFileProviderUri(ctx, file)
        ?: return CommAttachment.Failure("无法为附件生成可分享的 URI：${file.absolutePath}")
    return CommAttachment.Ok(uri, commMimeFromName(file.name))
}

private fun commFileProviderUri(ctx: ToolContext, file: File): Uri? {
    val authority = "${ctx.appContext.packageName}.fileprovider"
    return try {
        FileProvider.getUriForFile(ctx.appContext, authority, file)
    } catch (e: IllegalArgumentException) {
        try {
            val dir = File(ctx.appContext.cacheDir, "email_attachments").apply { mkdirs() }
            val copy = File(dir, file.name)
            file.inputStream().use { input ->
                copy.outputStream().use { output -> input.copyTo(output) }
            }
            FileProvider.getUriForFile(ctx.appContext, authority, copy)
        } catch (e2: Exception) {
            null
        }
    } catch (e: Exception) {
        null
    }
}


private fun commContactExists(resolver: ContentResolver, contactId: Long): Boolean =
    resolver.query(
        Contacts.CONTENT_URI,
        arrayOf(Contacts._ID),
        "${Contacts._ID}=?",
        arrayOf(contactId.toString()),
        null,
    )?.use { it.moveToFirst() } ?: false

private fun commRawContactId(resolver: ContentResolver, contactId: Long): Long? =
    resolver.query(
        RawContacts.CONTENT_URI,
        arrayOf(RawContacts._ID),
        "${RawContacts.CONTACT_ID}=?",
        arrayOf(contactId.toString()),
        null,
    )?.use { if (it.moveToFirst()) it.getLong(0) else null }

private fun commRawContactOwner(resolver: ContentResolver, rawContactId: Long): Long? =
    resolver.query(
        RawContacts.CONTENT_URI,
        arrayOf(RawContacts.CONTACT_ID),
        "${RawContacts._ID}=?",
        arrayOf(rawContactId.toString()),
        null,
    )?.use { if (it.moveToFirst()) it.getLong(0) else null }

private fun commFirstDataRow(resolver: ContentResolver, contactId: Long, mimeType: String): Long? =
    resolver.query(
        Data.CONTENT_URI,
        arrayOf(Data._ID),
        "${Data.CONTACT_ID}=? AND ${Data.MIMETYPE}=?",
        arrayOf(contactId.toString(), mimeType),
        "${Data._ID} ASC",
    )?.use { if (it.moveToFirst()) it.getLong(0) else null }

private fun commInsertName(resolver: ContentResolver, rawContactId: Long, name: String): Boolean =
    resolver.insert(
        Data.CONTENT_URI,
        ContentValues().apply {
            put(Data.RAW_CONTACT_ID, rawContactId)
            put(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
            put(StructuredName.DISPLAY_NAME, name)
            put(StructuredName.GIVEN_NAME, name)
        },
    ) != null

private fun commInsertPhone(resolver: ContentResolver, rawContactId: Long, phone: String): Boolean =
    resolver.insert(
        Data.CONTENT_URI,
        ContentValues().apply {
            put(Data.RAW_CONTACT_ID, rawContactId)
            put(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
            put(Phone.NUMBER, phone)
            put(Phone.TYPE, Phone.TYPE_MOBILE)
        },
    ) != null

private fun commInsertEmail(resolver: ContentResolver, rawContactId: Long, email: String): Boolean =
    resolver.insert(
        Data.CONTENT_URI,
        ContentValues().apply {
            put(Data.RAW_CONTACT_ID, rawContactId)
            put(Data.MIMETYPE, Email.CONTENT_ITEM_TYPE)
            put(Email.ADDRESS, email)
            put(Email.TYPE, Email.TYPE_HOME)
        },
    ) != null

private fun Cursor.commValue(column: String): String? {
    val index = getColumnIndex(column)
    return if (index >= 0 && !isNull(index)) getString(index) else null
}

private fun Cursor.commLong(column: String): Long {
    val index = getColumnIndex(column)
    return if (index >= 0 && !isNull(index)) getLong(index) else 0L
}

private fun Cursor.commInt(column: String): Int {
    val index = getColumnIndex(column)
    return if (index >= 0 && !isNull(index)) getInt(index) else 0
}
