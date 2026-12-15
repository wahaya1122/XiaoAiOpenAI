package com.example.xiaoaiopenai.hook

import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.util.UUID

class XiaoAiInstructionBridge(private val cl: ClassLoader) {

    private val clsInstruction = cl.loadClass("com.xiaomi.ai.api.common.Instruction")
    private val clsInstructionHeader = cl.loadClass("com.xiaomi.ai.api.common.InstructionHeader")

    private val ctorInstruction: Constructor<*> = clsInstruction.getDeclaredConstructor()
    private val ctorHeader: Constructor<*> =
        clsInstructionHeader.getDeclaredConstructor(String::class.java, String::class.java)

    private val mHeaderSetId: Method = clsInstructionHeader.getMethod("setId", String::class.java)
    private val mHeaderSetDialogId: Method = clsInstructionHeader.getMethod("setDialogId", String::class.java)
    private val mInstSetHeader: Method = clsInstruction.getMethod("setHeader", clsInstructionHeader)
    private val mInstSetPayload: Method = clsInstruction.getMethod("setPayload", Any::class.java)
    private val mInstGetFullName: Method = clsInstruction.getMethod("getFullName")
    private val mInstGetDialogId: Method = clsInstruction.getMethod("getDialogId")
    private val mInstGetPayload: Method = clsInstruction.getMethod("getPayload")

    private val clsEvent = cl.loadClass("com.xiaomi.ai.api.common.Event")
    private val mEventGetFullName: Method = clsEvent.getMethod("getFullName")
    private val mEventGetId: Method = clsEvent.getMethod("getId")
    private val mEventGetPayload: Method = clsEvent.getMethod("getPayload")

    private val clsNlpRequest = cl.loadClass("com.xiaomi.ai.api.Nlp\$Request")
    private val mNlpRequestGetQuery: Method = clsNlpRequest.getMethod("getQuery")

    private val clsNlpRequestLlm = cl.loadClass("com.xiaomi.ai.api.Nlp\$RequestLargeLanguageModelContent")
    private val mNlpRequestLlmGetQuery: Method = clsNlpRequestLlm.getMethod("getQuery")

    private val clsRecognizeResult = cl.loadClass("com.xiaomi.ai.api.SpeechRecognizer\$RecognizeResult")
    private val mRecognizeIsFinal: Method = clsRecognizeResult.getMethod("isFinal")
    private val mRecognizeGetResults: Method = clsRecognizeResult.getMethod("getResults")
    private val clsRecognizeItem = cl.loadClass("com.xiaomi.ai.api.SpeechRecognizer\$RecognizeResultItem")
    private val mRecognizeItemGetText: Method = clsRecognizeItem.getMethod("getText")

    private val clsStartStream = cl.loadClass("com.xiaomi.ai.api.Nlp\$StartStream")
    private val clsFinishStream = cl.loadClass("com.xiaomi.ai.api.Nlp\$FinishStream")
    private val clsDialogFinish = cl.loadClass("com.xiaomi.ai.api.Dialog\$Finish")
    private val clsLlmContent = cl.loadClass("com.xiaomi.ai.api.Nlp\$LargeLanguageModelContent")
    private val mLlmContentSetBottomExplain: Method = clsLlmContent.getMethod("setBottomExplain", String::class.java)

    private val clsUpdateStreamProps = cl.loadClass("com.xiaomi.ai.api.Nlp\$UpdateStreamProperties")
    private val mSetSearchEnhancer: Method = clsUpdateStreamProps.getMethod("setIsSearchEnhancer", Boolean::class.javaPrimitiveType)
    private val mSetSimplySpeak: Method = clsUpdateStreamProps.getMethod("setIsSimplySpeak", Boolean::class.javaPrimitiveType)

    private val clsToastStream = cl.loadClass("com.xiaomi.ai.api.Template\$ToastStream")
    private val ctorToastStream: Constructor<*> = clsToastStream.getDeclaredConstructor(String::class.java)

    private val clsToastStreamStyle = cl.loadClass("com.xiaomi.ai.api.Template\$ToastStreamStyle")
    private val styleThinkingChain: Any = clsToastStreamStyle.enumConstants!!.first {
        (it as Enum<*>).name == "MICLAW_THINKING_CHAIN"
    }

    private val clsStyleToastStart = cl.loadClass("com.xiaomi.ai.api.Template\$StyleToastStreamStart")
    private val mStyleStartSetType: Method = clsStyleToastStart.getMethod("setStyleType", clsToastStreamStyle)
    private val mStyleStartSetTips: Method = clsStyleToastStart.getMethod("setTips", String::class.java)
    private val mStyleStartSetStopTips: Method = clsStyleToastStart.getMethod("setStopTips", String::class.java)
    private val mStyleStartSetInterruptTts: Method = clsStyleToastStart.getMethod("setInterruptTts", String::class.java)

    private val clsStyleToastFinish = cl.loadClass("com.xiaomi.ai.api.Template\$StyleToastStreamFinish")
    private val mStyleFinishSetType: Method = clsStyleToastFinish.getMethod("setStyleType", clsToastStreamStyle)
    private val mStyleFinishSetTips: Method = clsStyleToastFinish.getMethod("setTips", String::class.java)

    fun getEventFullName(event: Any): String? = mEventGetFullName.invoke(event) as? String

    fun getEventId(event: Any): String? = mEventGetId.invoke(event) as? String

    fun extractNlpRequestQuery(event: Any): String? {
        val payload = mEventGetPayload.invoke(event) ?: return null
        return when {
            clsNlpRequest.isInstance(payload) -> mNlpRequestGetQuery.invoke(payload) as? String
            clsNlpRequestLlm.isInstance(payload) -> mNlpRequestLlmGetQuery.invoke(payload) as? String
            else -> null
        }
    }

    fun getInstructionFullName(instruction: Any): String? = mInstGetFullName.invoke(instruction) as? String

    fun getInstructionDialogId(instruction: Any): String? {
        val opt = mInstGetDialogId.invoke(instruction) ?: return null
        val isPresent = opt.javaClass.getMethod("isPresent").invoke(opt) as? Boolean ?: false
        if (!isPresent) return null
        return opt.javaClass.getMethod("get").invoke(opt) as? String
    }

    fun extractFinalAsrText(instruction: Any): String? {
        val payload = mInstGetPayload.invoke(instruction) ?: return null
        if (!clsRecognizeResult.isInstance(payload)) return null
        val isFinal = mRecognizeIsFinal.invoke(payload) as? Boolean ?: false
        if (!isFinal) return null
        val list = mRecognizeGetResults.invoke(payload) as? List<*> ?: return null
        val first = list.firstOrNull() ?: return null
        return mRecognizeItemGetText.invoke(first) as? String
    }

    private fun buildInstruction(namespace: String, name: String, dialogId: String, payload: Any): Any {
        val header = ctorHeader.newInstance(namespace, name)
        mHeaderSetId.invoke(header, UUID.randomUUID().toString())
        mHeaderSetDialogId.invoke(header, dialogId)

        val inst = ctorInstruction.newInstance()
        mInstSetHeader.invoke(inst, header)
        mInstSetPayload.invoke(inst, payload)
        return inst
    }

    fun buildStartStream(dialogId: String): Any =
        buildInstruction("Nlp", "StartStream", dialogId, clsStartStream.getDeclaredConstructor().newInstance())

    fun buildLlmContent(dialogId: String, bottomExplain: String): Any {
        val payload = clsLlmContent.getDeclaredConstructor().newInstance()
        mLlmContentSetBottomExplain.invoke(payload, bottomExplain)
        return buildInstruction("Nlp", "LargeLanguageModelContent", dialogId, payload)
    }

    fun buildUpdateStreamProperties(dialogId: String): Any {
        val payload = clsUpdateStreamProps.getDeclaredConstructor().newInstance()
        mSetSearchEnhancer.invoke(payload, false)
        mSetSimplySpeak.invoke(payload, false)
        return buildInstruction("Nlp", "UpdateStreamProperties", dialogId, payload)
    }

    fun buildStyleToastStreamStart(dialogId: String): Any {
        val payload = clsStyleToastStart.getDeclaredConstructor().newInstance()
        mStyleStartSetType.invoke(payload, styleThinkingChain)
        mStyleStartSetTips.invoke(payload, "思考中")
        mStyleStartSetStopTips.invoke(payload, "思考已停止")
        mStyleStartSetInterruptTts.invoke(payload, "思考已停止")
        return buildInstruction("Template", "StyleToastStreamStart", dialogId, payload)
    }

    fun buildStyleToastStreamFinish(dialogId: String): Any {
        val payload = clsStyleToastFinish.getDeclaredConstructor().newInstance()
        mStyleFinishSetType.invoke(payload, styleThinkingChain)
        mStyleFinishSetTips.invoke(payload, "思考完成")
        return buildInstruction("Template", "StyleToastStreamFinish", dialogId, payload)
    }

    fun buildToastStream(dialogId: String, markdownText: String): Any {
        val escaped = markdownText.replace("<card", "&lt;card")
        val payload = ctorToastStream.newInstance(escaped)
        return buildInstruction("Template", "ToastStream", dialogId, payload)
    }

    fun buildFinishStream(dialogId: String): Any =
        buildInstruction("Nlp", "FinishStream", dialogId, clsFinishStream.getDeclaredConstructor().newInstance())

    fun buildDialogFinish(dialogId: String): Any =
        buildInstruction("Dialog", "Finish", dialogId, clsDialogFinish.getDeclaredConstructor().newInstance())
}
