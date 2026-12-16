package org.universalledger.foundation.va.ledger

import java.nio.file.{Files, Path, Paths}
import org.scalatest.funsuite.AnyFunSuite
import org.universalledger.foundation.va.corpus.StablePartyIdentity

/** The phase 1 registry is keyed on literal source ids (mostly 9 digits); APA master ids are padded to 10. A padded master id
  * must resolve to its registry id, exact keys must win, and PO literals must not use the padded-form fallback. */
class IdentityRegistryLookupSpec extends AnyFunSuite {
  import standardizeAndSort.{SourceIdentityCrosswalk, registryKeys}

  private val ns = "observed-canonical-vendor"
  private def rid(key: String): String = StablePartyIdentity.opaque(ns, key)

  private def withTemp(body: Path => Unit): Unit = {
    val root = Paths.get("../../session-run.tmp").toAbsolutePath.normalize()
    Files.createDirectories(root)
    val dir = Files.createTempDirectory(root, "identity-lookup-")
    def remove(f: java.io.File): Unit = { if (f.isDirectory) Option(f.listFiles()).getOrElse(Array.empty).foreach(remove); Files.deleteIfExists(f.toPath) }
    try body(dir) finally remove(dir.toFile)
  }

  test("registry key forms: exact first, then 9 digits, then bare; non-numeric and zero ids unchanged") {
    assert(registryKeys("0000000011") == Seq("0000000011", "000000011", "11"))
    assert(registryKeys("0867704355") == Seq("0867704355", "867704355"))
    assert(registryKeys("867704355") == Seq("867704355"))
    assert(registryKeys("1234567890") == Seq("1234567890"))
    assert(registryKeys("DB0007431") == Seq("DB0007431"))
    assert(registryKeys("0000000000") == Seq("0000000000"))
  }

  test("a padded master id resolves to the registry id of its 9-digit literal key") {
    val registry = Map("000000011" -> rid("000000011"), "867704355" -> rid("867704355"))
    val apa = new SourceIdentityCrosswalk("APA", Set("0000000011", "0867704355"), registry)
    assert(apa.encode("0000000011", "A") == rid("000000011"))
    assert(apa.encode("0867704355", "B") == rid("867704355"))
  }

  test("an exact registry key wins over the shorter form") {
    val registry = Map("0000000011" -> rid("0000000011"), "000000011" -> rid("000000011"))
    val apa = new SourceIdentityCrosswalk("APA", Set("0000000011"), registry)
    assert(apa.encode("0000000011", "A") == rid("0000000011"))
  }

  test("a master id with no registry key keeps the run-local observed id") {
    val apa = new SourceIdentityCrosswalk("APA", Set("0000000001"), Map("000000011" -> rid("000000011")))
    assert(apa.encode("0000000001", "A") == rid("0000000001"))
  }

  test("a PO literal that is not a master id uses its exact key only") {
    val registry = Map("000000011" -> rid("000000011"))
    val po = new SourceIdentityCrosswalk("PO", Set.empty, registry)
    assert(po.encode("000000011", "A") == rid("000000011"))
    // Not a registry key and not a master id: namespaced PO id, not the registered 9-digit one.
    assert(po.encode("0000000011", "A") == StablePartyIdentity.opaque("va-po-vendor", "0000000011"))
  }

  test("crosswalk validation accepts the registry id for a padded master origin and rejects a forged id") {
    withTemp { dir =>
      val registry = Map("000000011" -> rid("000000011"))
      val apa = new SourceIdentityCrosswalk("APA", Set("0000000011"), registry)
      apa.encode("0000000011", "A")
      val good = dir.resolve("IdentityCrosswalkFY2003.csv")
      apa.write(good)
      val (opaque, masters, _) = standardizeAndSort.validateIdentityCrosswalks(Seq(good -> "APA"))
      assert(opaque == Set(rid("000000011")))
      assert(masters == Map("0000000011" -> rid("000000011")))

      val forged = dir.resolve("forged").resolve("IdentityCrosswalkFY2003.csv")
      Files.createDirectories(forged.getParent)
      val lines = new String(Files.readAllBytes(good), "UTF-8").split("\n", -1)
      val forgedId = StablePartyIdentity.opaque(ns, "999999999")
      Files.write(forged, (lines.head + "\n" + lines(1).replace(rid("000000011"), forgedId) + "\n").getBytes("UTF-8"))
      val error = intercept[IllegalArgumentException](standardizeAndSort.validateIdentityCrosswalks(Seq(forged -> "APA")))
      assert(error.getMessage.contains("Invalid crosswalk assignment"))
    }
  }
}
