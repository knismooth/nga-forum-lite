package com.nga.forumlite.feature.post.publish

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nga.forumlite.core.model.ActionCheck
import com.nga.forumlite.core.model.NgaJson
import com.nga.forumlite.core.network.MultipartFilePart
import com.nga.forumlite.core.network.NgaApiClient
import com.nga.forumlite.core.network.NgaApiException
import com.nga.forumlite.core.network.spec.SpecRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import javax.inject.Inject

/** 发帖模式（架构说明 三态页 + 贴条快捷入口） */
enum class PublishMode { NEW, REPLY, QUOTE, MODIFY, TIETIAO }

/** 发布按钮状态机（界面规范：预检→上传中(进度)→提交中→成功/失败） */
sealed interface PublishState {
    data object Idle : PublishState

    data object Checking : PublishState

    data class Uploading(
        val current: Int,
        val total: Int,
    ) : PublishState

    data object Submitting : PublishState

    data class Success(
        val pid: Long,
    ) : PublishState

    data class Error(
        val message: String,
    ) : PublishState
}

data class AttachmentItem(
    val uri: Uri? = null,
    val localPath: String? = null,
    val fileName: String = "",
    val uploaded: Boolean = false,
    val attachInfo: String = "", // attachments:'..' 原始串
    val url: String = "", // 附件上传响应 url:'..'（正文 [img] 插入用）
    val uploadFailed: Boolean = false,
    val errorMsg: String = "",
)

/**
 * 发帖/回复/引用/编辑/贴条：
 * - 风控预检 → 附件上传（九宫格进度）→ 提交（签名+checksum 按 接口参考）；
 * - 草稿自动保存（防抖 2s）+ 草稿箱恢复；
 * - 投票随帖创建（newvote*，与主题共用）。
 */
@HiltViewModel
class PublishViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val api: NgaApiClient,
        private val intentStore: PublishIntentStore,
    ) : ViewModel() {
        val mode: PublishMode =
            runCatching {
                PublishMode.valueOf((savedStateHandle.get<String>("mode") ?: "NEW").uppercase())
            }.getOrDefault(PublishMode.NEW)

        val fid: String = savedStateHandle.get<String>("fid") ?: ""
        val tid: Long = savedStateHandle.get<String>("tid")?.toLongOrNull() ?: 0L
        val pid: Long = savedStateHandle.get<String>("pid")?.toLongOrNull() ?: 0L

        var subject: String = ""
        var content: String = ""
        var anony: Boolean = false

        /** 投票配置（选项/多选上限/时长） */
        var voteOptions: List<String> = emptyList()
        var voteMaxChoices: Int = 1
        var voteDurationDays: Int = 7

        private val _state = MutableStateFlow<PublishState>(PublishState.Idle)
        val state: StateFlow<PublishState> = _state.asStateFlow()

        private val _attachments = MutableStateFlow<List<AttachmentItem>>(emptyList())
        val attachments: StateFlow<List<AttachmentItem>> = _attachments.asStateFlow()

        /** 预检结果：上传地址/凭证/预检内容（由预检响应下发） */
        private var checkResult: ActionCheck? = null

        /** 图片上传完成后待插入正文的 [img] 标签（选图即传，UI 收集后插入文本框） */
        private val _pendingImgInsert = MutableStateFlow<String?>(null)
        val pendingImgInsert: StateFlow<String?> = _pendingImgInsert.asStateFlow()

        init {
            // 引用/回复/编辑目标楼层 → 标准 BBCode 格式预填
            intentStore.consume()?.let { post ->
                if (post.pid > 0L) {
                    // 头行里的显示名用被引用者用户名；拿不到名字时退回 UID
                    val quotedName = post.author.username.ifBlank { "UID:${post.author.uid}" }
                    val header =
                        "[pid=${post.pid},${post.tid},${post.lou}]Reply[/pid] " +
                            "[b]Post by [uid=${post.author.uid}]$quotedName[/uid] (${post.postdate}):[/b]"
                    content =
                        when (mode) {
                            PublishMode.MODIFY ->
                                // 编辑：原文预填
                                post.content
                            PublishMode.QUOTE -> "[quote]$header\n\n${post.content}\n[/quote]\n"
                            else -> "[b]Reply to $header[/b]\n"
                        }
                }
            }
            // 草稿自动保存/恢复按产品决策移除
        }

        fun onContentChanged(newContent: String) {
            content = newContent
        }

        fun onSubjectChanged(newSubject: String) {
            subject = newSubject
        }

        // ---------- 附件（逐个上传 + 进度 + 删除；选图即传并插入 [img]） ----------

        fun addAttachments(files: List<Pair<Uri, File>>) {
            val newItems =
                files.map { (uri, file) ->
                    AttachmentItem(uri = uri, localPath = file.absolutePath, fileName = file.name)
                }
            _attachments.value = _attachments.value + newItems
            // 服务端流程：选图后立即上传，把返回 url 插进正文（网页版可见的 [img] bbcode）
            viewModelScope.launch {
                try {
                    ensureCheck()
                    uploadAttachments()
                    newItems.forEach { item ->
                        val uploadedItem =
                            _attachments.value.firstOrNull {
                                it.localPath == item.localPath && it.uploaded
                            }
                        if (uploadedItem != null && uploadedItem.url.isNotBlank()) {
                            _pendingImgInsert.value = "[img]${uploadedItem.url}[/img]\n"
                        }
                    }
                } catch (e: Exception) {
                    // 上传异常不崩溃（曾闪退）；标记失败
                    println("NgaApi: attach upload error: ${e.message}")
                    val msg = e.message ?: "上传失败"
                    _attachments.value =
                        _attachments.value.map { a ->
                            if (newItems.any { it.localPath == a.localPath }) {
                                a.copy(uploadFailed = true, errorMsg = msg)
                            } else {
                                a
                            }
                        }
                } finally {
                    // 选图即传完成后复位发布状态机（否则"上传附件 1/1"一直转圈，反馈）
                    if (_state.value is PublishState.Uploading) {
                        _state.value = PublishState.Idle
                    }
                }
            }
        }

        fun removeAttachment(index: Int) {
            _attachments.value = _attachments.value.toMutableList().also { it.removeAt(index) }
        }

        /** UI 已消费图片插入事件（插入文本框后清除） */
        fun consumeImgInsert() {
            _pendingImgInsert.value = null
        }

        /**
         * 风控预检（幂等缓存）：响应携带上传地址/凭证/预检内容（实测）。
         * 选图即传与发布共用——上传必须先于预检取得 attach_url。
         */
        private suspend fun ensureCheck(): ActionCheck? {
            checkResult?.let { return it }
            val checkJson =
                api.executeJson(
                    SpecRegistry.postCheck(
                        fid = fid,
                        pid = pid,
                        tid = tid,
                        action =
                            when (mode) {
                                PublishMode.NEW -> "new"
                                PublishMode.REPLY -> "reply"
                                PublishMode.QUOTE -> "quote"
                                PublishMode.MODIFY -> "modify"
                                PublishMode.TIETIAO -> "tietiao"
                            },
                    ),
                )
            checkResult =
                runCatching {
                    NgaJson.decodeFromString(ActionCheck.serializer(), checkJson.toString())
                }.getOrNull()
            return checkResult
        }

        private suspend fun uploadAttachments(): List<String> {
            val pending = _attachments.value.filter { !it.uploaded && it.localPath != null }
            if (pending.isEmpty()) return _attachments.value.filter { it.uploaded }.map { it.attachInfo }

            // 上传地址/凭证来自预检响应（attach_url=https://img8.nga.cn/attach.php）
            val attachUrl = checkResult?.attachUrl
            if (attachUrl.isNullOrBlank()) {
                throw NgaApiException.ApiError(0, "预检未返回上传地址，请先发布一次或重试")
            }

            val results = mutableListOf<String>()
            _attachments.value.filter { it.uploaded }.forEach { results += it.attachInfo }

            pending.forEachIndexed { index, item ->
                _state.value = PublishState.Uploading(index + 1, pending.size)
                val file = File(item.localPath!!)
                val isImage = file.extension.lowercase() in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")
                val isGif = file.extension.equals("gif", ignoreCase = true)
                val mediaType =
                    when (file.extension.lowercase()) {
                        "jpg", "jpeg" -> "image/jpeg"
                        "png" -> "image/png"
                        "gif" -> "image/gif"
                        "webp" -> "image/webp"
                        else -> "application/octet-stream"
                    }.toMediaType()
                val fields =
                    linkedMapOf(
                        "v2" to "1",
                        "attachment_file1_watermark" to "",
                        "attachment_file1_dscp" to "",
                        "attachment_file1_url_utf8_name" to java.net.URLEncoder.encode(file.name, "utf-8"),
                        "fid" to fid,
                        "func" to "upload",
                        "attachment_file1_img" to if (isImage) "1" else "0",
                        "lite" to "js",
                        "auth" to (checkResult?.auth ?: ""),
                    )
                if (isGif) fields["mvimg"] = "1"
                val respText =
                    api.executeRawMultipart(
                        attachUrl,
                        fields,
                        listOf(
                            MultipartFilePart(
                                fieldName = "attachment_file1",
                                fileName = file.name,
                                requestBody = file.readBytes().toRequestBody(mediaType),
                            ),
                        ),
                    )
                val (attachInfo, url) = parseUploadResult(respText)
                results += attachInfo
                _attachments.value =
                    _attachments.value.map { a ->
                        if (a.localPath == item.localPath) {
                            a.copy(uploaded = true, attachInfo = attachInfo, url = url)
                        } else {
                            a
                        }
                    }
            }
            return results
        }

        /** 附件上传响应为混合文本（解析格式）：提取 attachments:'..' / attachments_check:'..' / url:'..' */
        private fun parseUploadResult(text: String): Pair<String, String> {
            fun extract(key: String): String {
                val idx = text.indexOf("$key:'")
                if (idx == -1) return ""
                val start = idx + key.length + 2
                val end = text.indexOf("'", start)
                return if (end > start) text.substring(start, end) else ""
            }
            val attachments = extract("attachments")
            val check = extract("attachments_check")
            val url = extract("url")
            val attachInfo = if (check.isNotBlank()) "$attachments|$check" else attachments
            return attachInfo to url
        }

        /** 预检 content 的实体解码（常见 HTML 实体） */
        private fun decodeHtmlEntities(text: String): String =
            text
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")

        // ---------- 发布（预检 → 提交） ----------

        fun publish() {
            if (content.isBlank() && _attachments.value.isEmpty()) {
                _state.value = PublishState.Error("内容不能为空")
                return
            }
            viewModelScope.launch {
                try {
                    // 1) 风控预检 → 响应携带上传地址/凭证/预检内容
                    _state.value = PublishState.Checking
                    ensureCheck()

                    // 2) 附件上传
                    val attachInfos = uploadAttachments()
                    val attachmentsStr = attachInfos.joinToString(",")
                    val attachmentsCheckStr = attachInfos.map { it.substringAfter('|', "") }.joinToString(",")

                    // 3) 提交（含 checksum）
                    _state.value = PublishState.Submitting
                    // 恒传 mention=true/false（content 是否纯数字）
                    val mention = if (Regex("[0-9]*").matches(content)) "true" else "false"
                    // 提交 content：预检返回 content 非空时前置（实体解码 + <br/>→\n 后拼接原文）
                    val submitContent =
                        checkResult
                            ?.content
                            ?.takeIf { it.isNotBlank() }
                            ?.let { c ->
                                decodeHtmlEntities(c).replace("<br/><br/>", "\n").replace("<br/>", "\n") + content
                            } ?: content
                    when (mode) {
                        PublishMode.NEW -> {
                            val vote =
                                if (voteOptions.isNotEmpty()) {
                                    SpecRegistry.NewVoteParams(voteOptions, maxChoices = voteMaxChoices, durationDays = voteDurationDays)
                                } else {
                                    null
                                }
                            api.executeJson(
                                SpecRegistry.newTopic(
                                    fid = fid,
                                    subject = subject,
                                    content = submitContent,
                                    anony = if (anony) 1 else 0,
                                    mention = mention,
                                    vote = vote,
                                    attachments = attachmentsStr,
                                    attachmentsCheck = attachmentsCheckStr,
                                ),
                            )
                        }
                        PublishMode.TIETIAO -> api.executeJson(SpecRegistry.tieTiao(tid, submitContent))
                        PublishMode.REPLY, PublishMode.QUOTE, PublishMode.MODIFY -> {
                            api.executeJson(
                                SpecRegistry.replyOrQuoteOrModify(
                                    act =
                                        when (mode) {
                                            PublishMode.REPLY -> SpecRegistry.PostAct.REPLY
                                            PublishMode.QUOTE -> SpecRegistry.PostAct.QUOTE
                                            else -> SpecRegistry.PostAct.MODIFY
                                        },
                                    tid = tid,
                                    pid = pid,
                                    fid = fid,
                                    content = submitContent,
                                    anony = anony,
                                    mention = mention,
                                    attachments = attachmentsStr,
                                    attachmentsCheck = attachmentsCheckStr,
                                ),
                            )
                        }
                    }

                    // 4) 成功：回跳帖子页对应楼层
                    _state.value = PublishState.Success(pid)
                } catch (e: NgaApiException.RiskControl) {
                    _state.value = PublishState.Error("操作被风控拦截，请稍后重试")
                } catch (e: NgaApiException) {
                    _state.value = PublishState.Error(e.message ?: "发布失败")
                }
            }
        }

        fun resetState() {
            _state.value = PublishState.Idle
        }
    }
