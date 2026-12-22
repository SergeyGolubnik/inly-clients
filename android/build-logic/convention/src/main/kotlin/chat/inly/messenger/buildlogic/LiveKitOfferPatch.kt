/*
 * LiveKitOfferPatch.kt
 * Inly Android · Сборка · Транспорт LiveKit
 *
 * Что делает: переносит исправление LiveKit #1097 в PeerConnectionTransport 2.32.0 (ADR-097).
 * Зачем: в релизе отсутствует защита начатого offer. Не затрагиваем другие debounce, E2EE и WebRTC.
 * Связи: InlyAndroidApplicationPlugin. Удалить вместе с LiveKitOffers при переходе на релиз с 4ac37475.
 */
package chat.inly.messenger.buildlogic

import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.InstrumentationParameters
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

/** Единственный класс SDK, в котором разрешена замена. */
private const val TRANSPORT = "io/livekit/android/room/PeerConnectionTransport"
/** Ожидание в миллисекундах, область транспорта и приостанавливаемая функция. */
private const val DEBOUNCE =
    "(JLkotlinx/coroutines/CoroutineScope;Lkotlin/jvm/functions/Function2;)Lkotlin/jvm/functions/Function1;"
/** Обработчик получает SDP и идентификатор предложения. */
private const val OFFER = "(Llivekit/org/webrtc/SessionDescription;I)V"

/** Меняет только создание таймера и проверяет закрытие перед передачей SDP. */
abstract class LiveKitOfferPatch : AsmClassVisitorFactory<InstrumentationParameters.None> {
    /** Вложенные классы и общая утилита SDK остаются исходными. */
    override fun isInstrumentable(classData: ClassData) = classData.className.replace('.', '/') == TRANSPORT

    /** Требуем ровно по одному совпадению в конструкторе и отправке. */
    override fun createClassVisitor(classContext: ClassContext, nextClassVisitor: ClassVisitor): ClassVisitor =
        object : ClassVisitor(Opcodes.ASM9, nextClassVisitor) {
            private var timers = 0
            private var sends = 0

            override fun visitMethod(
                access: Int, name: String, descriptor: String, signature: String?, exceptions: Array<out String>?,
            ): MethodVisitor {
                // Остальные методы передаём дальше без преобразований.
                val method = super.visitMethod(access, name, descriptor, signature, exceptions)
                if (name != "<init>" && name != "createAndSendOffer") return method
                return object : MethodVisitor(api, method) {
                    override fun visitMethodInsn(op: Int, owner: String, call: String, desc: String, itf: Boolean) {
                        if (name == "<init>" && op == Opcodes.INVOKESTATIC &&
                            owner == "io/livekit/android/util/CoroutineUtilKt" && call == "debounce" && desc == DEBOUNCE
                        ) {
                            timers++
                            super.visitMethodInsn(
                                op, "chat/inly/messenger/app/LiveKitOffers", "debounceOffer", desc, false,
                            )
                        } else if (name == "createAndSendOffer" && op == Opcodes.INVOKEINTERFACE &&
                            owner == "$TRANSPORT\$Listener" && call == "onOffer" && desc == OFFER
                        ) {
                            sends++
                            // На стеке listener, SDP и id. При закрытии пропускаем только callback,
                            // сохраняя штатный выход из withLock, включая освобождение mutex.
                            val send = Label()
                            val done = Label()
                            visitVarInsn(Opcodes.ALOAD, 0)
                            super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, TRANSPORT, "isClosed", "()Z", false)
                            visitJumpInsn(Opcodes.IFEQ, send)
                            visitInsn(Opcodes.POP2)
                            visitInsn(Opcodes.POP)
                            visitJumpInsn(Opcodes.GOTO, done)
                            visitLabel(send)
                            super.visitMethodInsn(op, owner, call, desc, itf)
                            visitLabel(done)
                        } else {
                            super.visitMethodInsn(op, owner, call, desc, itf)
                        }
                    }
                }
            }

            override fun visitEnd() {
                check(timers == 1 && sends == 1) {
                    "Изменился транспорт LiveKit, пересмотреть ADR-097" // журнал
                }
                super.visitEnd()
            }
        }
}
