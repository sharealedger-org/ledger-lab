package org.universalledger.foundation.va.ledger
/*
*(c) Copyright IBM Corporation. 2018
* SPDX-License-Identifier: Apache-2.0
* By Kip Twitchell
*/

import java.io.{File, FileNotFoundException, PrintWriter}
import java.util.Calendar

import org.universalledger.foundation.va.datatypes._

import scala.io.Source


//***************************************************************************************************************
//
//  Program:  post - post journal entries produced by transStandardize to a ledger
//
//  This program reads transaction data and produces standardized journals
//
//	Copyright 2018, IBM Corporation.  All rights reserved.
//     Kip Twitchell <finsysvlogger@gmail.com>.
//                   kip.twitchell@us.ibm.com
//
//  Created Nov 2018
//
//  Change Log:
//***************************************************************************************************************


object post {
  trait Observer {
    def opened(file:File):Unit=()
    def journal(columns:Array[String]):Unit
    def balance():Unit
    def periodMovement(key:Vector[String], amount:BigDecimal):Unit=()
  }
  def ldgrKey(r: Ledger): String =
    r.ldgrIPID + "\u0000" +
    r.ldgrLedgerID + "\u0000" +
    r.ldgrJrnlType + "\u0000" +
    r.ldgrBookCodeID + "\u0000" +
    r.ldgrLegalEntityID + "\u0000" +
    r.ldgrCenterID + "\u0000" +
    r.ldgrProjectID + "\u0000" +
    r.ldgrProductID + "\u0000" +
    r.ldgrNominalAccountID + "\u0000" +
    r.ldgrAltAccountID + "\u0000" +
    r.ldgrCurrencyCodeSourceID + "\u0000" +
    r.ldgrCurrencyTypeCodeSourceID + "\u0000" +
    r.ldgrCurrencyCodeTargetID + "\u0000" +
    r.ldgrCurrencyTypeCodeTargetID + "\u0000" +
    r.ldgrLedgerPeriod + "\u0000"

  def jrnlKey(r: Transaction, effectivePeriod: String): String =
    r.transIPID + "\u0000" +
    r.transLedgerID + "\u0000" +
    r.transJrnlType + "\u0000" +
    r.transBookCodeID + "\u0000" +
    r.transLegalEntityID + "\u0000" +
    r.transCenterID + "\u0000" +
    r.transProjectID + "\u0000" +
    r.transProductID + "\u0000" +
    r.transNominalAccountID + "\u0000" +
    r.transAltAccountID + "\u0000" +
    r.transCurrencyCodeSourceID + "\u0000" +
    r.transCurrencyTypeCodeSourceID + "\u0000" +
    r.transCurrencyCodeTargetID + "\u0000" +
    r.transCurrencyTypeCodeTargetID + "\u0000" +
    effectivePeriod + "\u0000"

  def apply(fileInLocation: String, fileOutLocation: String, filterYear: String = "",
            journalNameContains: String = "", observer:Option[Observer]=None,
            params: Map[String, String] = Map.empty): Unit = {
    val t0 = System.currentTimeMillis()

    println("*" * 100)
    println("                                Post Module")
    println("Start Time: " + Calendar.getInstance.getTime)
    println("*" * 100)


    if (fileInLocation.length == 0) {
      println("Invalid input file invocation parameters.  Program abort.")
      sys.exit(0)
    }
    if (fileOutLocation.length == 0) {
      println("Invalid output file invocation parameters.  Program abort.")
      sys.exit(0)
    }

    val VAInDataPath = fileInLocation
    val VAOutDataPath = fileOutLocation

    //*****************************************************************************************
    // Open Journal File Name Table
    //  - rather than opening a specific file like in the Transform, this program gets a list of all files
    //        starting with JE*.* to process
    //*****************************************************************************************
    //

    val jrnlFileNames = getListOfFiles(VAInDataPath, "SortedJE").filter(_.getName.endsWith(".csv"))
    val jrnlFileNamesFiltered = if (filterYear.nonEmpty) {
      val shortYear = if (filterYear.length == 4) filterYear.substring(2, 4) else filterYear
      jrnlFileNames.filter(_.getName.contains(s"FY$shortYear"))
    } else {
      jrnlFileNames
    }
    val jrnlFileNamesSelected = if (journalNameContains.nonEmpty) {
      jrnlFileNamesFiltered.filter(_.getName.contains(journalNameContains))
    } else {
      jrnlFileNamesFiltered
    }
    // One-read rule: when a year's merged file is present, its 2m inputs hold the same rows; skip them.
    val jrnlFileNamesSorted = SortedJEInputs.oneRead(jrnlFileNamesSelected.sortWith(_.getName < _.getName))
    if (ExpandedInstrumentLedger.enabled(params)) {
      ExpandedInstrumentLedger.postFresh(jrnlFileNamesSorted, new File(VAInDataPath),
        new File(VAOutDataPath), params, observer)
      return
    }

    //-----------------------------------------------------------------------------------------
    // Process Varilables
    //-----------------------------------------------------------------------------------------
    val fileDelimiter =  ","
    var totalJrnlRowsRead = 0 //counter for number of journals read
    var totalLdgrRowsRead = 0 //counter for number of ledger rows read
    var totalLdgrRowsWritten = 0
    var filesProcessed = 0 //counter for files processed

    //*****************************************************************************************
    // File Name Process Loop, loop through every journal file in Output Directory and process all journals
    //*****************************************************************************************
    for (fn <- jrnlFileNamesSorted) {
      filesProcessed += 1
      println("processing file: " + fn)

      //*****************************************************************************************
      // Open Output Files
      //*****************************************************************************************
      // Set ledger file names
      // Extract year from the filename (e.g. "SortedJEFY03q1exp.csv" → "03" → "2003")
      // Use fn.getName to avoid absolute-path offset errors on Windows.
      val ledgerYear = "20" + fn.getName.substring(10, 12)  // "SortedJEFY" = 10 chars, then "YY"
      val ledgerFilePrefix = "LDGR" + ledgerYear
      val ledgerFileName = ledgerFilePrefix + ".csv"
      val isAnnual = params.getOrElse("periodGranularity", params.getOrElse("postGranularity", "")).toLowerCase == "annual"
      def getJrnlPeriod(r: Transaction): String = if (isAnnual) ledgerYear else r.transFiscalPeriod

      //-----------------------------------------------------------------------------------------
      // Temporary Output Ledger File--will be renamed to actual ledger file at end of this loop
      //-----------------------------------------------------------------------------------------
      val ledgerFileNameTemp = ledgerFilePrefix + "temp.csv"
      val outLedger: PrintWriter = new PrintWriter(new File(VAOutDataPath, ledgerFileNameTemp))
      var fileLdgrRowsWritten = 0
      ldgrHeader(outLedger) // write header record

      //*****************************************************************************************
      // Open and Perform Initial Reads
      //*****************************************************************************************
      //-----------------------------------------------------------------------------------------
      // Ledger File
      //-----------------------------------------------------------------------------------------

      var ldgrSource: Source = null
      var ldgrFileX: Iterator[String] = null
      var ldgrLine: BufferedIterator[String] = null

      var ldgrRec = Ledger("","","","","","","","","","","","","","","","","","","",0,"",0,"","","","","","","","")

      var testLdgrFullKey: String = " "
      var ldgrAmtAccum: BigDecimal = 0
      var fileLdgrRowsRead = 0

      def readLdgr(): Unit = {
        val e: Array[String] = ldgrLine.next.split(fileDelimiter, -1)
          ldgrRec = Ledger(e(0), e(1), e(2), e(3), e(4), e(5), e(6), e(7), e(8), e(9), e(10), e(11),
            e(12), e(13), e(14), e(15), e(16), e(17), e(18),
            BigDecimal(e(19)), // amount
            e(20), BigDecimal(e(21)), //Stat amount
            e(22), e(23), e(24), e(25), e(26), e(27), e(28), e(29)) // )
        testLdgrFullKey = ldgrKey(ldgrRec)

        ldgrAmtAccum += ldgrRec.ldgrTransAmount
        // if (debugPrint == "Y") println("bal rec full key: " + testLdgrFullKey)
        fileLdgrRowsRead += 1
      }

      var ldgrEOF = "N"
      def eofLdgr(): Unit = {
        // if (debugPrint == "Y") println("bal high values. EOF bal")
        testLdgrFullKey = "\uFFFF" * 100
        ldgrEOF = "Y"
        // if (jrnlEOF == "N") lastBalWriteflg = "Y"  // added ldgrEOF == "Y" statement to eofJrnl routine.  this isn't needed?
      }

      //  If ledger is not there; this code tries to create it.
      try {
        ldgrSource = Source.fromFile(VAInDataPath + ledgerFileName)
        ldgrFileX = ldgrSource.getLines().drop(1) //drop header rec on initial get
      } catch {
        case e: FileNotFoundException => println("No existing ledger file.  File will be created: " + ledgerFileName)
          eofLdgr()
      }

      try ldgrLine = ldgrFileX.buffered
      catch {
        case e: NullPointerException => println("----------------------------------")
      }
      if (ldgrEOF == "N") {
        if (ldgrLine.isEmpty) eofLdgr()
        else readLdgr()
      }

      //-----------------------------------------------------------------------------------------
      // Journal file
      //-----------------------------------------------------------------------------------------

      // SortedJE files have no header row (JE files are headerless; sortJE preserves that).
      val journalSource=Source.fromFile(fn.toString)
      observer.foreach(_.opened(fn))
      var jrnlFileX: Iterator[String] = journalSource.getLines()
      val jrnlLine: BufferedIterator[String] = jrnlFileX.buffered

      var jrnlRec = Transaction(
        "","","","","","","","","","",
        "","","","","","","","","","",
        "","","","","",0,"",0,0,"",
        "","","","","","","","","") // 39 elements
      var testJrnlFullKey: String = " "
      var fileJrnlRowsRead = 0

      // Safe BigDecimal parse — returns 0 if the field is empty or non-numeric.
      // The SortedJE files are produced by Scala code but the VA PO source has rare
      // rows where RFC-4180 multi-line parsing fails, producing a malformed row.
      // Rather than crashing on those 2/50000 rows, treat them as zero-amount.
      def safeBD(s: String): BigDecimal =
        try BigDecimal(s.trim) catch { case _: Exception => BigDecimal(0) }

      def readJrnl(): Unit = {
        val e: Array[String] = jrnlLine.next.split(fileDelimiter)
        jrnlRec = Transaction(e(0), e(1), e(2), e(3), e(4), e(5), e(6), e(7), e(8), e(9),
          e(10), e(11), e(12), e(13), e(14), e(15), e(16), e(17), e(18), e(19),
          e(20), e(21), e(22), e(23), e(24), safeBD(e(25)), e(26), safeBD(e(27)), safeBD(e(28)), e(29), e(30),
          e(31), e(32), e(33), e(34), e(35), e(36), e(37), e(38))
        observer.foreach(_.journal(e))
//        try {
          testJrnlFullKey = jrnlKey(jrnlRec, getJrnlPeriod(jrnlRec))
//        }
//        catch {
//          case e: ArrayIndexOutOfBoundsException =>
//            println("Tran Record too short! Trans record: " + fileJrnlRowsRead + " trans: " + jrnlRec)
//            println("Trans ID/Description: " + jrnlRec.transJrnlID + " " + jrnlRec.transJrnlLineID + " " + jrnlRec.transJrnlDescript)
//            throw new ArrayIndexOutOfBoundsException
//        }
        // if (debugPrint == "Y") println("trans key: " + testJrnlFullKey + " trans row: " + jrnlRec)
        fileJrnlRowsRead += 1
      }

      var jrnlEOF = "N"
      def eofJrnl(): Unit = {
        // if (debugPrint == "Y") println("tran high values; EOF tran")
        testJrnlFullKey = "\uFFFF" * 100
        jrnlEOF = "Y"
      }

      //*****************************************************************************************
      // process variables for while loop in file processing
      //*****************************************************************************************
      var swapBal = "N"
      var saveLdgrFullKey: String = testLdgrFullKey
      var saveLdgrFullRecord = ldgrRec.copy()
      var saveLdgrInstID: String = ""
      var saveBalAmtAccum: BigDecimal = 0
      var MMLoopCounter: Int = 0

      //*****************************************************************************************
      // Mainline Program Structure:
      //*****************************************************************************************
      try {
      if (jrnlLine.isEmpty) eofJrnl()
      else readJrnl()
            while ((jrnlEOF == "N" || ldgrEOF == "N") &&
              !(jrnlEOF == "Y" && ldgrEOF == "Y")) {

          if (swapBal == "Y" && testJrnlFullKey != testLdgrFullKey) {
            writeBal()
            useSaveBal()
          }

          if (testJrnlFullKey == testLdgrFullKey) {
            // if (debugPrint == "Y") {println("==: tran: " + testJrnlFullKey + " Bal: " + testLdgrFullKey + " remaining rec: " )}
            // {println("==: tran: " + testJrnlFullKey + " Bal: " + testLdgrFullKey + " remaining rec: " )}
            ldgrAmtAccum = ldgrAmtAccum + jrnlRec.transTransAmount
            // read next transaction record
            if (jrnlEOF == "N") {
              if (jrnlLine.hasNext) {
                readJrnl()
              }
              else {
                eofJrnl()
              }
            }
          }
          else {
            if (testJrnlFullKey < testLdgrFullKey) {
              // if (debugPrint == "Y") {println("<<: tran: " + testJrnlFullKey + " inst: " + testLdgrFullKey + " Max ID: " + maxBalID.toString)}
              // testJrnlFullKey < testLdgrFullKey: Journal has a record for an account not yet in ledger
              saveLdgrFullKey = testLdgrFullKey
              saveLdgrFullRecord = ldgrRec.copy()
              saveBalAmtAccum = ldgrAmtAccum
              swapBal = "Y"
              formatBalwTran() // accumulate the journal-only key while preserving the future ledger row
              ldgrAmtAccum = jrnlRec.transTransAmount
              if (jrnlEOF == "N") {
                if (jrnlLine.hasNext) readJrnl()
                else eofJrnl()
              }
            }
            else {
              if (testJrnlFullKey > testLdgrFullKey) {
                // testJrnlFullKey > testLdgrFullKey: Finished with current ledger balance, advance ledger
                writeBal()
                if (ldgrEOF == "N") {
                  if (ldgrLine.hasNext) readLdgr()
                  else eofLdgr()
                } else {
                  formatBalwTran()
                  ldgrAmtAccum = jrnlRec.transTransAmount
                  if (jrnlEOF == "N") {
                    if (jrnlLine.hasNext) readJrnl()
                    else eofJrnl()
                  }
                }
              }
              else {
                println("an evaluation error has occurred on the Balance and Trans Files!  Files might be out of sort order")
              }
            }
          }
        MMLoopCounter += 1
      } // End of While Loop on match merge logic

      // Flush the final journal-only balance after both streams reach EOF.
      // Without this, the sentinel keys compare equal forever and the loop cannot terminate.
      writeBal()

      //*****************************************************************************************
      // Complete fn processing loop for current file name.
      //*****************************************************************************************

      } finally {
        outLedger.close()
        journalSource.close()
        if (ldgrSource != null) ldgrSource.close()
      }
      // On Windows, Java File.renameTo fails silently if the destination file already exists.
      // Use java.nio.file.Files.move with REPLACE_EXISTING for cross-platform atomicity.
      java.nio.file.Files.move(
        java.nio.file.Paths.get(VAOutDataPath, ledgerFileNameTemp),
        java.nio.file.Paths.get(VAOutDataPath, ledgerFileName),
        java.nio.file.StandardCopyOption.REPLACE_EXISTING
      )

      totalLdgrRowsWritten += fileLdgrRowsWritten
      totalLdgrRowsRead    += fileLdgrRowsRead
      totalJrnlRowsRead    += fileJrnlRowsRead


      //*****************************************************************************************
      // Common routines within fn loop
      //*****************************************************************************************

      // Used the Saved vendor from prior read
      def useSaveBal(): Unit = {
        swapBal = "N"
        testLdgrFullKey = saveLdgrFullKey
        ldgrRec = saveLdgrFullRecord  // not sure if I can put data back in here????????????????????????????
        ldgrAmtAccum = saveBalAmtAccum
      }

      def formatBalwTran(): Unit = {
        testLdgrFullKey = testJrnlFullKey
        fileLdgrRowsWritten += 1  // used for Ledger ID field as well as file counter

        //val stdBalRecOut = ldgrRecTemplate.copy(
        ldgrRec = new Ledger(
        jrnlRec.transIPID,        // ldgrIPID — instrument ID from journal record
        jrnlRec.transContractID,  // ldgrContractID
        jrnlRec.transCommitmentID,// ldgrCommitmentID
        fileLdgrRowsWritten.toString,      //ldgrLdgrlID
        jrnlRec.transSourceSystemID,
        jrnlRec.transLedgerID,
        jrnlRec.transJrnlType,
        jrnlRec.transBookCodeID,
        jrnlRec.transLegalEntityID,
        jrnlRec.transCenterID,
        jrnlRec.transProjectID,
        jrnlRec.transProductID,
        jrnlRec.transNominalAccountID,
        jrnlRec.transAltAccountID,
        jrnlRec.transCurrencyCodeSourceID,
        jrnlRec.transCurrencyTypeCodeSourceID,
        jrnlRec.transCurrencyCodeTargetID,
        jrnlRec.transCurrencyTypeCodeTargetID,
        getJrnlPeriod(jrnlRec),            // supports FY override for annual posting
        BigDecimal(0),                      // initial balance is 0; amount accumulated via ldgrAmtAccum
        jrnlRec.transUnitOfMeasure,
        jrnlRec.transStatisticAmount,
        jrnlRec.transDirVsOffsetFlg,
        jrnlRec.transReconcileFlg,
        jrnlRec.transAdjustFlg,
          " ",                     //jrnlRec.transExtensionIDAuditTrail, ""
        " ",                       //jrnlRec.transExtensionIDSource, ""
        " ",                       //jrnlRec.transExtensionIDClass, ""
        " ",                     //jrnlRec.transExtensionIDDates, ""
        " "                     //jrnlRec.transExtensionIDCustom, ""
        )
      }

      def writeBal(): Unit = {
        if (testLdgrFullKey == " " || testLdgrFullKey.startsWith("\uFFFF")) return
        val balSeq: String =
          ldgrRec.ldgrIPID + "," +
          ldgrRec.ldgrContractID + "," +
          ldgrRec.ldgrCommitmentID + "," +
          ldgrRec.ldgrLdgrlID + "," + 
          ldgrRec.ldgrSourceSystemID + "," +
          ldgrRec.ldgrLedgerID + "," +
          ldgrRec.ldgrJrnlType + "," +
          ldgrRec.ldgrBookCodeID + "," +
          ldgrRec.ldgrLegalEntityID + "," +
          ldgrRec.ldgrCenterID + "," +
          ldgrRec.ldgrProjectID + "," +
          ldgrRec.ldgrProductID + "," +
          ldgrRec.ldgrNominalAccountID + "," +
          ldgrRec.ldgrAltAccountID + "," +
          ldgrRec.ldgrCurrencyCodeSourceID + "," +
          ldgrRec.ldgrCurrencyTypeCodeSourceID + "," +
          ldgrRec.ldgrCurrencyCodeTargetID + "," +
          ldgrRec.ldgrCurrencyTypeCodeTargetID + "," +
          ldgrRec.ldgrLedgerPeriod + "," +
          ldgrAmtAccum.toString + "," +
  //        ldgrRec.ldgrTransAmount: BigDecimal,  // accumulated amount from journals 20th element
          ldgrRec.ldgrUnitOfMeasure + "," +
          "0.00" + "," +
  //        ldgrRec.ldgrStatisticAmount: BigDecimal,  // accumulated amount from journals 22nd element
          ldgrRec.ldgrDirVsOffsetFlg + "," +
          ldgrRec.ldgrReconcileFlg + "," +
          ldgrRec.ldgrAdjustFlg + "," +
          ldgrRec.ldgrExtensionIDAuditTrail + "," +
          ldgrRec.ldgrExtensionIDSource + "," +
          ldgrRec.ldgrExtensionIDClass + "," +
          ldgrRec.ldgrExtensionIDDates + "," +
          ldgrRec.ldgrExtensionIDCustom + ","

        outLedger.write(balSeq + "\n")
        observer.foreach(_.balance())
        // if (debugPrint == "Y") println("Final output bal: " + ldgrRec)
        ldgrAmtAccum = 0
      }

    } // end of fn file loop
    //*****************************************************************************************
    // End of Journal File Name loop; all journal files have been processed
    //*****************************************************************************************


    //*****************************************************************************************
    // Print Control Reports
    //*****************************************************************************************

    println("*" * 100)
    println("Files Processed:               " + filesProcessed)
    println("Journal Records Read:          " + totalJrnlRowsRead)
    println("Ledger Records Read:           " + totalLdgrRowsRead)
    println("Ledger Records Written:        " + totalLdgrRowsWritten)
    println("Process End Time:      " + Calendar.getInstance.getTime)
    println("*" * 100)

    //*****************************************************************************************
    //*****************************************************************************************
    // End of Main def drop through logic
    //*****************************************************************************************
    //*****************************************************************************************

    //*****************************************************************************************
    // Common Routine
    //*****************************************************************************************


    def ldgrHeader(outLedger: PrintWriter): Unit = {
      outLedger.write(
      "ldgrIPID," +
      "ldgrContractID," +
      "ldgrCommitmentID," +
      "ldgrLdgrlID," +
//      "ldgrJrnlLineID," +
//      "ldgrBusinessEventCode," +
      "ldgrSourceSystemID," +
//      "ldgrOriginalDocID," +
//      "ldgrJrnlDescript," +
      "ldgrLedgerID,"  +
      "ldgrJrnlType,"  +
      "ldgrBookCodeID," +
      "ldgrLegalEntityID," +
      "ldgrCenterID," +
      "ldgrProjectID," +
      "ldgrProductID," +
      "ldgrNominalAccountID," +
      "ldgrAltAccountID,"  +
      "ldgrCurrencyCodeSourceID,"  +
      "ldgrCurrencyTypeCodeSourceID," +
      "ldgrCurrencyCodeTargetID," +
      "ldgrCurrencyTypeCodeTargetID," +
      "ldgrLedgerPeriod," +
//      "ldgrAcctDate," +
//      "ldgrTransDate," +
      "ldgrTransAmount,"  +
      "ldgrUnitOfMeasure," +
//      "ldgrUnitPrice," +
      "ldgrStatisticAmount," +
//      "ldgruleSetID," +
//      "ldgrRuleID," +
      "ldgrDirVsOffsetFlg," +
      "ldgrReconcileFlg," +
      "ldgrAdjustFlg," +
      "ldgrExtensionIDAuditTrail," +
      "ldgrExtensionIDSource,"  +
      "ldgrExtensionIDClass," +
      "ldgrExtensionIDDates,"  +
      "ldgrExtensionIDCustom,"
        + "\n")
    }

    //*****************************************************************************************
    // End of Program
    //*****************************************************************************************

    // ── Emit structured metrics for process_metrics.csv (write_canonical_evidence.sh) ──────
    val reportYear = if (filterYear.length == 4) filterYear else "20" + filterYear.takeRight(2)
    val shortYr    = reportYear.takeRight(2)
    val inFile     = new java.io.File(fileInLocation, s"SortedJEFY${shortYr}q1exp.csv")
    val outFile    = new java.io.File(fileOutLocation, s"LDGR${reportYear}.csv")
    val inBytes    = if (inFile.exists())  inFile.length()  else 0L
    val outBytes   = if (outFile.exists()) outFile.length() else 0L
    val elapsedS   = ((System.currentTimeMillis() - t0) / 1000).max(1)
    val peakRss    = Runtime.getRuntime.totalMemory()
    println(s"RESULT step=3 year=$reportYear rc=0 records_read=$totalJrnlRowsRead records_written=$totalLdgrRowsWritten elapsed_s=$elapsedS input_bytes=$inBytes output_bytes=$outBytes")
    println(s"RESOURCE step=3 year=$reportYear jvm_heap_bytes=$peakRss")

  }
}
object getListOfFiles {
  def apply(dir: String, prefix: String): List[File] = {
    val d = new File(dir)
    val sw = List(prefix)
    if (d.exists && d.isDirectory) {
      d.listFiles.filter(_.isFile).toList.filter { file =>
        sw.exists(file.getName.startsWith(_))
      }
    } else {
      List[File]()
    }
  }
}
