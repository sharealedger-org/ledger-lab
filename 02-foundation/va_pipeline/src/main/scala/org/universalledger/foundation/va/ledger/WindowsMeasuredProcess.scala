package org.universalledger.foundation.va.ledger

import com.sun.jna.{Function, Memory, Native, NativeLibrary}
import java.lang.reflect.InvocationTargetException

/** Measures the current Scala JVM, not child processes or a process tree. */
object WindowsMeasuredProcess {
  final case class Metrics(pid: Long, peakWorkingSet: Long, userTicks: Long, kernelTicks: Long) {
    def line: String = {
      def seconds(ticks: Long): String = (BigDecimal(ticks) / BigDecimal(10000000)).bigDecimal.toPlainString
      s"WINDOWS_PROCESS_RESOURCE pid=$pid peak_working_set_bytes=$peakWorkingSet " +
        s"cpu_user_seconds=${seconds(userTicks)} cpu_system_seconds=${seconds(kernelTicks)}"
    }
  }

  def capture(): Metrics = {
    require(System.getProperty("os.name").startsWith("Windows"), "Windows process metrics require Windows")
    val kernel = NativeLibrary.getInstance("kernel32")
    def function(name: String): Function = kernel.getFunction(name, Function.ALT_CONVENTION)
    val current = function("GetCurrentProcess").invokePointer(Array.empty[AnyRef])
    val memory = new Memory(8L + 8L * Native.SIZE_T_SIZE)
    memory.clear()
    memory.setInt(0, memory.size().toInt)
    val memoryResult = function("K32GetProcessMemoryInfo").invokeInt(
      Array[AnyRef](current, memory, Int.box(memory.size().toInt)))
    if (memoryResult == 0) throw new IllegalStateException(s"K32GetProcessMemoryInfo failed: ${Native.getLastError}")
    val peak = if (Native.SIZE_T_SIZE == 8) memory.getLong(8) else java.lang.Integer.toUnsignedLong(memory.getInt(8))
    val creation = new Memory(8); val exit = new Memory(8); val kernelTime = new Memory(8); val userTime = new Memory(8)
    val timeResult = function("GetProcessTimes").invokeInt(Array[AnyRef](current, creation, exit, kernelTime, userTime))
    if (timeResult == 0) throw new IllegalStateException(s"GetProcessTimes failed: ${Native.getLastError}")
    val metrics = Metrics(ProcessHandle.current().pid(), peak, userTime.getLong(0), kernelTime.getLong(0))
    require(metrics.peakWorkingSet > 0 && metrics.userTicks >= 0 && metrics.kernelTicks >= 0, "Invalid Windows process counters")
    metrics
  }

  def main(args: Array[String]): Unit = {
    require(args.nonEmpty, "A Scala main class is required")
    capture()
    val target = Class.forName(args(0)).getMethod("main", classOf[Array[String]])
    try target.invoke(null, args.drop(1): AnyRef)
    catch { case e: InvocationTargetException => throw e.getCause }
    finally println(capture().line)
  }
}
