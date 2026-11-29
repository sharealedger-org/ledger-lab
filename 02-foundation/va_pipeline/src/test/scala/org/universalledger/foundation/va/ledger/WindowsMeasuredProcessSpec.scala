package org.universalledger.foundation.va.ledger

import java.lang.management.ManagementFactory
import java.io.ByteArrayOutputStream
import org.scalatest.funsuite.AnyFunSuite

object WindowsMeasuredProcessSpecTarget {
  def main(args: Array[String]): Unit = {
    if (args.headOption.contains("fail")) throw new IllegalStateException("target failed")
    println(s"TARGET args=${args.mkString(",")}")
  }
}

class WindowsMeasuredProcessSpec extends AnyFunSuite {
  test("Windows counters track process CPU and peak working set") {
    if (!System.getProperty("os.name").startsWith("Windows")) cancel("Windows-only process counters")
    val before = WindowsMeasuredProcess.capture()
    val memory = new Array[Byte](32 * 1024 * 1024)
    var i = 0
    while (i < memory.length) { memory(i) = 1; i += 4096 }
    val after = WindowsMeasuredProcess.capture()
    val cpu = ManagementFactory.getPlatformMXBean(classOf[com.sun.management.OperatingSystemMXBean]).getProcessCpuTime
    val nativeCpu = (after.userTicks + after.kernelTicks) * 100L
    assert(after.pid == before.pid && after.pid == ProcessHandle.current().pid())
    assert(after.peakWorkingSet >= before.peakWorkingSet && after.peakWorkingSet >= memory.length)
    assert(after.userTicks >= before.userTicks && after.kernelTicks >= before.kernelTicks)
    assert(cpu >= nativeCpu && cpu - nativeCpu < 1000000000L)
    assert(memory(0) == 1)
  }

  test("wrapper invokes target and emits one receipt without hiding target failures") {
    if (!System.getProperty("os.name").startsWith("Windows")) cancel("Windows-only process counters")
    val target = "org.universalledger.foundation.va.ledger.WindowsMeasuredProcessSpecTarget"
    val output = new ByteArrayOutputStream()
    Console.withOut(output) {
      WindowsMeasuredProcess.main(Array(target, "one", "two"))
      val thrown = intercept[IllegalStateException] {
        WindowsMeasuredProcess.main(Array(target, "fail"))
      }
      assert(thrown.getMessage == "target failed")
    }
    val lines = output.toString("UTF-8").linesIterator.toList
    assert(lines.contains("TARGET args=one,two"))
    assert(lines.count(_.startsWith("WINDOWS_PROCESS_RESOURCE ")) == 2)
  }
}
