package com.example

import com.example.data.ActivityFilterCriteria
import com.example.data.AppLanguage
import com.example.data.AppStrings
import com.example.data.AppThemeMode
import com.example.data.AuditLedgerEvent
import com.example.data.BackendTier
import com.example.data.CacheEvictionWorker
import com.example.data.DashboardPerspective
import com.example.data.DateRangeFilter
import com.example.data.FindingItem
import com.example.data.GoogleAppsScriptSnippet
import com.example.data.LsrRepository
import com.example.data.OnboardingUserDraft
import com.example.data.OnboardingValidationError
import com.example.data.ProjectSetupConfig
import com.example.data.ReportExporter
import com.example.security.AntiTamperCrypto
import com.example.security.IntegrityStatus
import com.example.security.SecurityNetworkClient
import com.example.security.SecurityVault
import com.example.security.TamperReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ScaleFeaturesUnitTest {

    @Test
    fun findingSla_criticalRuleUses24Hours() {
        val createdAt = 1_700_000_000_000L
        val finding = FindingItem(
            id = 1,
            ruleId = "WAH-01",
            category = "Working at Height",
            itemText = "Harness not anchored",
            standardRef = "IOGP 459",
            area = "Platform 04",
            inspectorName = "Rully",
            isCritical = true,
            status = "OPEN",
            timestamp = createdAt
        )

        val twentyHoursLater = createdAt + 20L * 3_600_000L
        assertFalse(finding.isOverdue(twentyHoursLater))
        assertEquals(4L, finding.slaRemainingHours(twentyHoursLater))

        val twentyFiveHoursLater = createdAt + 25L * 3_600_000L
        assertTrue(finding.isOverdue(twentyFiveHoursLater))
        assertEquals(-1L, finding.slaRemainingHours(twentyFiveHoursLater))
    }

    @Test
    fun findingSla_highRiskUses72HoursAndClosedNeverOverdue() {
        val createdAt = 1_700_000_000_000L
        val openHigh = FindingItem(
            id = 2,
            ruleId = "LOTO-02",
            category = "Energy Isolation",
            itemText = "Tag missing",
            standardRef = "OSHA 1910.147",
            area = "Workshop B",
            inspectorName = "Rully",
            isCritical = false,
            status = "OPEN",
            timestamp = createdAt
        )

        val fortyEightHoursLater = createdAt + 48L * 3_600_000L
        assertFalse(openHigh.isOverdue(fortyEightHoursLater))
        assertEquals(24L, openHigh.slaRemainingHours(fortyEightHoursLater))

        val eightyHoursLater = createdAt + 80L * 3_600_000L
        assertTrue(openHigh.isOverdue(eightyHoursLater))

        val closedFinding = openHigh.copy(status = "CLOSED")
        assertFalse(closedFinding.isOverdue(eightyHoursLater))
    }

    @Test
    fun reportExporter_csvEscapeQuotesAndFlattensNewlines() {
        val escaped = ReportExporter.csvEscape("Line 1\n\"Quoted\" Value, Area A")
        assertEquals("\"Line 1 \"\"Quoted\"\" Value, Area A\"", escaped)
    }

    @Test
    fun reportExporter_csvEscapeNeutralizesFormulaInjection() {
        assertEquals("\"'=cmd|'/C calc'!A0\"", ReportExporter.csvEscape("=cmd|'/C calc'!A0"))
        assertEquals("\"'+SUM(A1:A2)\"", ReportExporter.csvEscape("+SUM(A1:A2)"))
        assertEquals("\"'-1+1\"", ReportExporter.csvEscape("-1+1"))
        assertEquals("\"'@SUM(1+1)\"", ReportExporter.csvEscape("@SUM(1+1)"))
        assertEquals("\"'\t=1\"", ReportExporter.csvEscape("\t=1"))
    }

    @Test
    fun complianceScore_excludesNaAndMatchesSurveyViewFormula() {
        assertEquals(80, LsrRepository.calculateComplianceScore(yesCount = 8, noCount = 2))
        assertEquals(100, LsrRepository.calculateComplianceScore(yesCount = 0, noCount = 0))
        assertEquals(0, LsrRepository.calculateComplianceScore(yesCount = 0, noCount = 5))
    }

    @Test
    fun rbac_segregationOfDutiesPreventsSelfPicAndContractorApproval() {
        val finding = FindingItem(
            id = 10,
            ruleId = "WAH-01",
            category = "Working at Height",
            itemText = "Harness missing",
            standardRef = "IOGP 459",
            area = "WHP-01",
            inspectorName = "Budi",
            assignedPicName = "Ahmad",
            assignedPicEmail = "ahmad@contractor.co.id",
            isCritical = true,
            status = "ACTION_SUBMITTED",
            timestamp = 1_700_000_000_000L
        )

        assertTrue(
            com.example.ui.LsrViewModel.canManageOrVerifyFinding(
                userEmail = "budi@nusantara-epc.co.id",
                userRole = "Lead HSE Inspector",
                finding = finding
            )
        )
        assertFalse(
            com.example.ui.LsrViewModel.canManageOrVerifyFinding(
                userEmail = "AHMAD@contractor.co.id",
                userRole = "Lead HSE Inspector",
                finding = finding
            )
        )
        assertFalse(
            com.example.ui.LsrViewModel.canManageOrVerifyFinding(
                userEmail = "other@contractor.co.id",
                userRole = "Contractor Field PIC",
                finding = finding
            )
        )
        // Another Lead HSE Inspector who did NOT create this finding cannot close it
        assertFalse(
            com.example.ui.LsrViewModel.canManageOrVerifyFinding(
                userEmail = "another.lead@nusantara-epc.co.id",
                userRole = "Lead HSE Inspector",
                finding = finding,
                userName = "Siti Aminah"
            )
        )

        // Take Action: ONLY assigned PIC can submit when status is OPEN
        val openFinding = finding.copy(status = "OPEN")
        assertTrue(
            com.example.ui.LsrViewModel.canSubmitFindingAction(
                userEmail = "ahmad@contractor.co.id",
                userName = "Ahmad",
                finding = openFinding
            )
        )
        assertFalse(
            com.example.ui.LsrViewModel.canSubmitFindingAction(
                userEmail = "budi@nusantara-epc.co.id",
                userName = "Budi",
                finding = openFinding
            )
        )
        // Once submitted (In Progress / ACTION_SUBMITTED), PIC cannot submit again
        assertFalse(
            com.example.ui.LsrViewModel.canSubmitFindingAction(
                userEmail = "ahmad@contractor.co.id",
                userName = "Ahmad",
                finding = finding
            )
        )
    }

    @Test
    fun localization_scaleKeysResolveInBothLanguages() {
        val keys = listOf(
            "feed_search_placeholder",
            "feed_load_more",
            "feed_pending_sync",
            "feed_sync_now",
            "feed_clear_read",
            "feed_today",
            "feed_this_week",
            "feed_older",
            "export_pdf_btn",
            "export_csv_btn",
            "sla_overdue",
            "sla_remaining",
            "photo_evidence_title",
            "photo_take_camera",
            "perspective_label",
            "no_records_title",
            "no_records_desc",
            "filter_sheet_title",
            "filter_sheet_subtitle",
            "filter_date_label",
            "filter_date_all",
            "filter_date_today",
            "filter_date_7d",
            "filter_date_30d",
            "filter_user_label",
            "filter_lsr_label",
            "filter_company_label",
            "filter_location_label",
            "filter_apply_btn",
            "filter_reset_btn",
            "direct_comm_title",
            "direct_comm_desc",
            "send_reminder_btn",
            "chat_placeholder",
            "theme_mode_title",
            "theme_system",
            "theme_light",
            "theme_dark",
            "sync_state_syncing",
            "sync_state_instant",
            "sync_pull_gas_btn",
            "sync_last_at",
            "paging_loading_more",
            "paging_retry_btn",
            "paging_end_findings",
            "paging_end_feed",
            "paging_end_notifications",
            "paging_error_append"
        )
        keys.forEach { key ->
            val idVal = AppStrings.get(key, AppLanguage.ID)
            val enVal = AppStrings.get(key, AppLanguage.EN)
            assertNotEquals("Missing ID string for $key", key, idVal)
            assertNotEquals("Missing EN string for $key", key, enVal)
            assertTrue("Empty ID string for $key", idVal.isNotBlank())
            assertTrue("Empty EN string for $key", enVal.isNotBlank())
        }
    }

    @Test
    fun dashboardPerspective_enumContainsAllFourPerspectives() {
        assertEquals(4, DashboardPerspective.entries.size)
    }

    @Test
    fun appThemeMode_containsSystemLightDark() {
        assertEquals(
            listOf(AppThemeMode.SYSTEM, AppThemeMode.LIGHT, AppThemeMode.DARK),
            AppThemeMode.entries
        )
    }

    @Test
    fun googleAppsScriptSnippet_containsBiDirectionalDoGetAndDoPost() {
        assertTrue(GoogleAppsScriptSnippet.DEFAULT_WEBHOOK_URL.endsWith("/exec"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("function doGet(e)"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("function doPost(e)"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("supportsPull: true"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("update_finding"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("LockService.getScriptLock()"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("SpreadsheetApp.flush()"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("sanitizeSheetText"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("getHeaderMapFromRow"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("isSamePersonServer"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("var SHEET_USERS = \"user\""))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("function setupSheets()"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("register_user"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("login_user"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("hashPasswordServer"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("validateRequestToken"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("APP_API_TOKEN"))
        assertFalse(GoogleAppsScriptSnippet.CODE_GS.contains("setCellByHeader(sheet, headerMap, r, \"password\""))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("version: \"4.0\""))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("Audit_Ledger"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("append_ledger"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("APPEND_ONLY_VIOLATION"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("Observations"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("Master_Settings"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("saveEvidencePhotoToDrive"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("https://lh3.googleusercontent.com/d/"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("eObs_Photos"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("LSR_Photos"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("newObservationReport"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("updateObservationReport"))
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("loginEObsInSheet"))
    }

    @Test
    fun mergeDirectoryUsers_prioritizesGasSheetFieldsAndKeepsFirestoreProjects() {
        val fsUser = com.example.data.FirestoreUser(
            uid = "fb_123",
            displayName = "Budi Lama",
            email = "budi@zakum.com",
            company = "Unassigned",
            position = "Not Set",
            projectIds = listOf("proj-a")
        )
        val gasUser = com.example.data.FirestoreUser(
            uid = "gas_999",
            displayName = "Budi Santoso",
            email = "BUDI@zakum.com",
            company = "PT Zakum",
            position = "HSE Supervisor"
        )
        val extraGas = com.example.data.FirestoreUser(
            uid = "gas_111",
            displayName = "Siti",
            email = "siti@zakum.com",
            company = "PT Zakum",
            position = "Field PIC"
        )

        val merged = com.example.ui.LsrViewModel.mergeDirectoryUsers(listOf(fsUser), listOf(gasUser, extraGas))
        assertEquals(2, merged.size)
        val budi = merged.first { it.email.equals("budi@zakum.com", ignoreCase = true) }
        assertEquals("fb_123", budi.uid)
        assertEquals("Budi Santoso", budi.displayName)
        assertEquals("PT Zakum", budi.company)
        assertEquals("HSE Supervisor", budi.position)
        assertEquals(listOf("proj-a"), budi.projectIds)
    }

    @Test
    fun adminDatabaseLock_verifiesHashedPasswordAndRejectsWrongInputs() {
        assertTrue(com.example.ui.LsrViewModel.verifyAdminDatabasePassword("hasan2811"))
        assertTrue(com.example.ui.LsrViewModel.verifyAdminDatabasePassword("  hasan2811  "))
        assertFalse(com.example.ui.LsrViewModel.verifyAdminDatabasePassword("wrongpass"))
        assertFalse(com.example.ui.LsrViewModel.verifyAdminDatabasePassword(""))
    }

    @Test
    fun mutationLock_protectsOptimisticEditsFor25Seconds() {
        val t0 = 1_700_000_000_000L
        assertTrue(LsrRepository.isTimestampWithinMutationLock(t0, t0))
        assertTrue(LsrRepository.isTimestampWithinMutationLock(t0, t0 + 24_999L))
        assertFalse(LsrRepository.isTimestampWithinMutationLock(t0, t0 + 25_000L))
        assertFalse(LsrRepository.isTimestampWithinMutationLock(0L, t0))

        assertEquals(
            "1700000000000_wah-01_platform 04",
            LsrRepository.buildFindingKey(t0, " WAH-01 ", " Platform 04 ")
        )
    }

    @Test
    fun appStrings_formatRelativeSyncHandlesReadyAndRecent() {
        assertEquals("Siap Sinkron", AppStrings.formatRelativeSync(0L, AppLanguage.ID))
        assertEquals("Ready to Sync", AppStrings.formatRelativeSync(0L, AppLanguage.EN))
        assertEquals("Baru saja", AppStrings.formatRelativeSync(System.currentTimeMillis(), AppLanguage.ID))
    }

    @Test
    fun activityFilterCriteria_matchesAllDimensionsAndCountsActive() {
        val now = 1_700_000_000_000L
        val threeDaysAgo = now - 3L * 86_400_000L
        val tenDaysAgo = now - 10L * 86_400_000L

        val criteria = ActivityFilterCriteria(
            dateRange = DateRangeFilter.LAST_7_DAYS,
            userName = "Rully",
            lsrType = "Working at Height",
            company = "PT Zakum Offshore",
            location = "Platform 04"
        )
        assertEquals(5, criteria.activeCount)

        assertTrue(
            criteria.matches(
                timestamp = threeDaysAgo,
                users = listOf("Rully Beriandi", "Ahmad PIC"),
                lsrTypes = "Working at Height, Lifting Operations",
                itemCompany = "PT Zakum Offshore",
                itemLocation = "Platform 04",
                now = now
            )
        )

        assertFalse(
            criteria.matches(
                timestamp = tenDaysAgo,
                users = listOf("Rully Beriandi"),
                lsrTypes = "Working at Height",
                itemCompany = "PT Zakum Offshore",
                itemLocation = "Platform 04",
                now = now
            )
        )

        assertFalse(
            criteria.matches(
                timestamp = threeDaysAgo,
                users = listOf("Budi"),
                lsrTypes = "Working at Height",
                itemCompany = "PT Zakum Offshore",
                itemLocation = "Platform 04",
                now = now
            )
        )

        assertFalse(
            criteria.matches(
                timestamp = threeDaysAgo,
                users = listOf("Rully Beriandi"),
                lsrTypes = "Confined Space",
                itemCompany = "PT Zakum Offshore",
                itemLocation = "Platform 04",
                now = now
            )
        )

        assertFalse(
            criteria.matches(
                timestamp = threeDaysAgo,
                users = listOf("Rully Beriandi"),
                lsrTypes = "Working at Height",
                itemCompany = "Other Co",
                itemLocation = "Platform 04",
                now = now
            )
        )

        assertFalse(
            criteria.matches(
                timestamp = threeDaysAgo,
                users = listOf("Rully Beriandi"),
                lsrTypes = "Working at Height",
                itemCompany = "PT Zakum Offshore",
                itemLocation = "Workshop A",
                now = now
            )
        )

        val todayOnly = ActivityFilterCriteria(dateRange = DateRangeFilter.TODAY)
        assertEquals(1, todayOnly.activeCount)
        assertTrue(
            todayOnly.matches(
                timestamp = now - 60_000L,
                users = emptyList(),
                lsrTypes = "",
                itemCompany = "",
                itemLocation = "",
                now = now
            )
        )
        assertFalse(
            todayOnly.matches(
                timestamp = threeDaysAgo,
                users = emptyList(),
                lsrTypes = "",
                itemCompany = "",
                itemLocation = "",
                now = now
            )
        )
    }

    @Test
    fun l1WindowCap_retainsBoundedItemsWithoutDuplicates() {
        val existing = (1..200).toList()
        val incoming = (190..280).toList()
        val capped = LsrRepository.capL1Window(
            existing = existing,
            incoming = incoming,
            keySelector = { it },
            maxItems = 250
        )
        assertEquals(250, capped.size)
        assertEquals(capped.distinct().size, capped.size)
        assertEquals(31, capped.first())
        assertEquals(280, capped.last())
    }

    @Test
    fun cacheEviction_neverEvictsUnsyncedOrOpenFindings() {
        val now = 1_700_000_000_000L
        val cutoff = now - 7L * 86_400_000L
        val oldTime = cutoff - 60_000L
        val freshTime = cutoff + 60_000L

        assertTrue(CacheEvictionWorker.isSafeToEvictFinding(isSynced = true, status = "CLOSED", cachedAt = oldTime, cutoffTimestamp = cutoff))
        assertFalse(CacheEvictionWorker.isSafeToEvictFinding(isSynced = false, status = "CLOSED", cachedAt = oldTime, cutoffTimestamp = cutoff))
        assertFalse(CacheEvictionWorker.isSafeToEvictFinding(isSynced = true, status = "OPEN", cachedAt = oldTime, cutoffTimestamp = cutoff))
        assertFalse(CacheEvictionWorker.isSafeToEvictFinding(isSynced = true, status = "ACTION_SUBMITTED", cachedAt = oldTime, cutoffTimestamp = cutoff))
        assertFalse(CacheEvictionWorker.isSafeToEvictFinding(isSynced = true, status = "REOPENED", cachedAt = oldTime, cutoffTimestamp = cutoff))
        assertFalse(CacheEvictionWorker.isSafeToEvictFinding(isSynced = true, status = "CLOSED", cachedAt = freshTime, cutoffTimestamp = cutoff))
    }

    @Test
    fun eobsTrackerStats_computesCloseOutPlusOpenEquals100AndExcludesPositive() {
        val sample = listOf(
            com.example.data.EObsObservationEntity(
                tenantKey = "cf:demo",
                observationId = "OBS-01",
                generalContractor = "PT Alpha",
                location = "Rig 1",
                typeOfFinding = "Positive Observation",
                findingSeverity = "Positive Observation",
                status = "Closed"
            ),
            com.example.data.EObsObservationEntity(
                tenantKey = "cf:demo",
                observationId = "OBS-02",
                generalContractor = "PT Alpha",
                location = "Rig 1",
                typeOfFinding = "Unsafe Act",
                findingSeverity = "Major",
                status = "Closed"
            ),
            com.example.data.EObsObservationEntity(
                tenantKey = "cf:demo",
                observationId = "OBS-03",
                generalContractor = "PT Beta",
                location = "Rig 2",
                typeOfFinding = "Unsafe Condition",
                findingSeverity = "Serious",
                status = "Open",
                isOverdue = true
            ),
            com.example.data.EObsObservationEntity(
                tenantKey = "cf:demo",
                observationId = "OBS-04",
                generalContractor = "PT Beta",
                location = "Rig 2",
                typeOfFinding = "Near Miss",
                findingSeverity = "Minor",
                status = "In Progress"
            )
        )

        val stats = com.example.data.EObsTrackerStats.computeTrackerStats(sample)
        assertEquals(4, stats.totalRecords)
        assertEquals(1, stats.positiveCount)
        assertEquals(3, stats.totalNegative)
        assertEquals(1, stats.closedCount)
        assertEquals(2, stats.openCount)
        assertEquals(1, stats.inProgressCount)
        assertEquals(1, stats.overdueCount)
        assertEquals(33, stats.closeOutRate)
        assertEquals(67, stats.openRate)
        assertEquals(100, stats.closeOutRate + stats.openRate)
    }

    @Test
    fun eobsCompanyMatcher_matchesContractorNamesReliably() {
        assertTrue(com.example.data.EObsTrackerStats.isSameCompany("PT. Zakum Offshore", "Zakum Offshore"))
        assertTrue(com.example.data.EObsTrackerStats.isSameCompany("PT Zakum", "pt zakum"))
        assertFalse(com.example.data.EObsTrackerStats.isSameCompany("PT Alpha", "PT Beta"))
        assertFalse(com.example.data.EObsTrackerStats.isSameCompany("", "PT Alpha"))
    }

    @Test
    fun eobsGatewayConfig_andImageUrlResolution_supportCloudflareAndOwnGas() {
        val cfConfig = com.example.data.EObsGatewayConfig(
            mode = com.example.data.EObsGatewayMode.CLOUDFLARE_SAAS,
            cloudflareUrl = "https://app.hsse.tech/",
            clientId = "zakum"
        )
        assertTrue(cfConfig.isConfiguredForLogin())
        assertEquals("cf:zakum", cfConfig.tenantKey())
        assertEquals(
            "https://lh3.googleusercontent.com/d/1AbCdEfGhIjKlMnOpQrStUv",
            com.example.data.EObsRepository.resolveImageUrl(
                cfConfig,
                "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUv/view"
            )
        )
        assertEquals(
            "https://lh3.googleusercontent.com/d/1AbCdEfGhIjKlMnOpQrStUv",
            com.example.data.EObsRepository.resolveImageUrl(
                cfConfig,
                "/api/img?id=1AbCdEfGhIjKlMnOpQrStUv"
            )
        )

        val gasConfig = com.example.data.EObsGatewayConfig(
            mode = com.example.data.EObsGatewayMode.OWN_GAS,
            ownGasUrl = "https://script.google.com/macros/s/AKfycb123/exec"
        )
        assertTrue(gasConfig.isConfiguredForLogin())
        assertTrue(gasConfig.tenantKey().startsWith("gas:"))
        assertEquals(
            "https://lh3.googleusercontent.com/d/1AbCdEfGhIjKlMnOpQrStUv",
            com.example.data.EObsRepository.resolveImageUrl(
                gasConfig,
                "/api/img?id=1AbCdEfGhIjKlMnOpQrStUv"
            )
        )
    }

    @Test
    fun localization_eobsKeysResolveInBothLanguages() {
        val keys = listOf(
            "tab_eobs",
            "eobs_title",
            "eobs_subtitle",
            "eobs_gateway_title",
            "eobs_gateway_cf",
            "eobs_gateway_gas",
            "eobs_gateway_cf_desc",
            "eobs_gateway_gas_desc",
            "eobs_cf_url_label",
            "eobs_client_id_label",
            "eobs_gas_url_label",
            "eobs_tracker_gas_url_label",
            "eobs_groq_key_label",
            "eobs_save_gateway_btn",
            "eobs_login_title",
            "eobs_username_label",
            "eobs_code_label",
            "eobs_login_btn",
            "eobs_logout_btn",
            "eobs_tab_feed",
            "eobs_tab_new",
            "eobs_tab_tracker",
            "eobs_ai_assist_btn",
            "eobs_ai_assisting",
            "eobs_submit_btn",
            "eobs_take_action_btn",
            "eobs_confirm_rate_btn",
            "eobs_reopen_btn",
            "eobs_reminder_btn",
            "eobs_empty_feed_title",
            "eobs_empty_feed_desc",
            "eobs_closeout_rate",
            "eobs_open_rate"
        )
        keys.forEach { key ->
            val idVal = AppStrings.get(key, AppLanguage.ID)
            val enVal = AppStrings.get(key, AppLanguage.EN)
            assertNotEquals("Missing ID string for $key", key, idVal)
            assertNotEquals("Missing EN string for $key", key, enVal)
            assertTrue("Empty ID string for $key", idVal.isNotBlank())
            assertTrue("Empty EN string for $key", enVal.isNotBlank())
        }
    }

    @Test
    fun hsseSplashMeta_exposesBrandCopyright2025AndVersion1_1() {
        assertEquals("HSSE.Tech", com.example.ui.screens.HsseSplashMeta.BRAND_NAME)
        assertEquals("© 2025 HSSE.Tech", com.example.ui.screens.HsseSplashMeta.COPYRIGHT)
        assertEquals("Version 1.1", com.example.ui.screens.HsseSplashMeta.VERSION_LABEL)
    }

    @Test
    fun contextFormResolution_supportsBothLsrAndEobsModules() {
        assertEquals(
            com.example.ui.FeedModule.LSR,
            com.example.ui.LsrViewModel.resolveContextFormModule(com.example.ui.FeedModule.LSR)
        )
        assertEquals(
            com.example.ui.FeedModule.EOBS,
            com.example.ui.LsrViewModel.resolveContextFormModule(com.example.ui.FeedModule.EOBS)
        )
    }

    @Test
    fun localization_unifiedShellKeysResolveInBothLanguages() {
        val keys = listOf(
            "header_brand",
            "feed_mode_lsr",
            "feed_mode_eobs",
            "form_lsr_btn",
            "form_eobs_btn",
            "my_pic_tasks",
            "demo_login_title",
            "demo_login_subtitle",
            "sidebar_modules",
            "sidebar_settings",
            "sidebar_support",
            "nav_lsr_recap",
            "nav_tracker",
            "profile_menu_profile",
            "profile_menu_settings",
            "profile_menu_support",
            "profile_menu_logout",
            "support_feedback_title",
            "support_feedback_hint",
            "support_wa_btn"
        )
        keys.forEach { key ->
            val idVal = AppStrings.get(key, AppLanguage.ID)
            val enVal = AppStrings.get(key, AppLanguage.EN)
            assertNotEquals("Missing ID string for $key", key, idVal)
            assertNotEquals("Missing EN string for $key", key, enVal)
            assertTrue("Empty ID string for $key", idVal.isNotBlank())
            assertTrue("Empty EN string for $key", enVal.isNotBlank())
        }
    }

    @Test
    fun localization_antiTamperKeysResolveInBothLanguages() {
        val keys = listOf(
            "verify_integrity_title",
            "verify_integrity_btn",
            "integrity_status_verified",
            "integrity_status_tampered",
            "integrity_status_empty",
            "late_entry_toggle",
            "late_entry_incident_date",
            "late_entry_reason",
            "captured_at_locked",
            "gps_time_locked",
            "server_receipt_label",
            "photo_sha256_label",
            "record_hash_label",
            "prev_hash_label",
            "camera_vault_btn",
            "camera_vault_only_note",
            "append_only_badge"
        )
        keys.forEach { key ->
            val idVal = AppStrings.get(key, AppLanguage.ID)
            val enVal = AppStrings.get(key, AppLanguage.EN)
            assertNotEquals("Missing ID string for $key", key, idVal)
            assertNotEquals("Missing EN string for $key", key, enVal)
            assertTrue("Empty ID string for $key", idVal.isNotBlank())
            assertTrue("Empty EN string for $key", enVal.isNotBlank())
        }
    }

    @Test
    fun antiTamperCrypto_eObsAndLsrChainVerifyAndDetectTamper() {
        val t1 = 1_750_000_000_000L
        val photoHash1 = AntiTamperCrypto.sha256Hex("jpeg-bytes-1")
        val ev1Base = AuditLedgerEvent(
            sequenceIndex = 1L,
            recordId = "OBS-1001",
            module = "EOBS",
            eventType = "EOBS_CREATE",
            category = "Unsafe Condition",
            status = "Open",
            actorId = "Budi",
            capturedAt = t1,
            gpsTime = t1 + 500L,
            serverReceivedAt = t1 + 2_000L,
            latitude = -6.2088,
            longitude = 106.8456,
            accuracyMeters = 4.5f,
            photoSha256 = photoHash1,
            prevHash = AntiTamperCrypto.GENESIS_HASH,
            recordHash = "",
            entryFlag = "LATE_ENTRY",
            incidentDate = "2025-06-15 10:00",
            lateEntryReason = "Offshore blind spot"
        )
        val ev1 = ev1Base.copy(recordHash = AntiTamperCrypto.computeRecordHashForEvent(ev1Base))

        val t2 = t1 + 60_000L
        val ev2Base = AuditLedgerEvent(
            sequenceIndex = 2L,
            recordId = "LSR-2001",
            module = "LSR",
            eventType = "LSR_AUDIT_NON_COMPLIANT",
            lsrRuleId = "WAH-01",
            category = "Working at Height",
            status = "OPEN",
            actorId = "Rully",
            capturedAt = t2,
            gpsTime = t2,
            serverReceivedAt = t2 + 1_000L,
            latitude = -6.2090,
            longitude = 106.8460,
            accuracyMeters = 3.0f,
            photoSha256 = AntiTamperCrypto.EMPTY_PHOTO_HASH,
            prevHash = ev1.recordHash,
            recordHash = ""
        )
        val ev2 = ev2Base.copy(recordHash = AntiTamperCrypto.computeRecordHashForEvent(ev2Base))

        val validReport = AntiTamperCrypto.verifyLedgerChain(
            events = listOf(ev1, ev2),
            localPhotoHashResolver = { e -> if (e.recordId == "OBS-1001") photoHash1 else null }
        )
        assertEquals(IntegrityStatus.VERIFIED_AUDITABLE, validReport.status)
        assertEquals(2, validReport.verifiedRows)
        assertEquals(0, validReport.tamperedRows)
        assertEquals(t1, ev1.capturedAt)
        assertEquals("LATE_ENTRY", ev1.entryFlag)

        // Tamper 1 character in category -> HASH_MISMATCH
        val tamperedCategory = validReport.let {
            AntiTamperCrypto.verifyLedgerChain(
                events = listOf(ev1.copy(category = "Unsafe Act"), ev2),
                localPhotoHashResolver = { photoHash1 }
            )
        }
        assertEquals(IntegrityStatus.TAMPERED, tamperedCategory.status)
        assertTrue(tamperedCategory.results[0].failureReasons.contains(TamperReason.HASH_MISMATCH))

        // Tamper photo bytes -> PHOTO_HASH_MISMATCH
        val tamperedPhoto = AntiTamperCrypto.verifyLedgerChain(
            events = listOf(ev1, ev2),
            localPhotoHashResolver = { e -> if (e.recordId == "OBS-1001") AntiTamperCrypto.sha256Hex("tampered") else null }
        )
        assertEquals(IntegrityStatus.TAMPERED, tamperedPhoto.status)
        assertTrue(tamperedPhoto.results[0].failureReasons.contains(TamperReason.PHOTO_HASH_MISMATCH))

        // Missing row / broken prevHash -> CHAIN_BROKEN
        val brokenChain = AntiTamperCrypto.verifyLedgerChain(events = listOf(ev2))
        assertEquals(IntegrityStatus.TAMPERED, brokenChain.status)
        assertTrue(brokenChain.results[0].failureReasons.contains(TamperReason.CHAIN_BROKEN))

        // Clock drift > 5 minutes -> CLOCK_ANOMALY_GPS_DRIFT
        val clockDriftBase = ev1Base.copy(gpsTime = t1 + 10L * 60_000L)
        val clockDrift = clockDriftBase.copy(recordHash = AntiTamperCrypto.computeRecordHashForEvent(clockDriftBase))
        val driftReport = AntiTamperCrypto.verifyLedgerChain(
            events = listOf(clockDrift),
            localPhotoHashResolver = { photoHash1 }
        )
        assertEquals(IntegrityStatus.TAMPERED, driftReport.status)
        assertTrue(driftReport.results[0].failureReasons.contains(TamperReason.CLOCK_ANOMALY_GPS_DRIFT))
    }

    @Test
    fun securityVault_aes256GcmRoundTripEncryptsAndDecrypts() {
        val rawKey = ByteArray(32) { i -> (i + 7).toByte() }
        val secret = "{\"token\":\"jwt_abc123\",\"groq\":\"gsk_secret\"}"
        val cipher = SecurityVault.encryptWithRawKeyForTest(rawKey, secret)
        assertTrue(cipher.startsWith("ENC_GCM_V1:"))
        assertFalse(cipher.contains("jwt_abc123"))
        assertEquals(secret, SecurityVault.decryptWithRawKeyForTest(rawKey, cipher))
    }

    @Test
    fun securityNetworkClient_enforcesHttpsAndSignsRequestsDeterministically() {
        assertTrue(SecurityNetworkClient.isValidHttpsUrl("https://app.hsse.tech/api"))
        assertFalse(SecurityNetworkClient.isValidHttpsUrl("http://app.hsse.tech/api"))
        assertThrows(IllegalArgumentException::class.java) {
            SecurityNetworkClient.requireHttpsUrl("http://insecure.example.com/exec")
        }

        val sig1 = SecurityNetworkClient.computeRequestSignature("{\"a\":1}", 1_750_000_000_000L, "secret-k")
        val sig2 = SecurityNetworkClient.computeRequestSignature("{\"a\":1}", 1_750_000_000_000L, "secret-k")
        val sigDiff = SecurityNetworkClient.computeRequestSignature("{\"a\":2}", 1_750_000_000_000L, "secret-k")
        assertEquals(64, sig1.length)
        assertEquals(sig1, sig2)
        assertNotEquals(sig1, sigDiff)
    }

    @Test
    fun onboarding_generateProjectCodeAndValidationEnforcesHttpsAndNames() {
        assertEquals("ORB-7K2M", ProjectSetupConfig.generateProjectCode("Offshore Rig Bravo", "7K2M"))
        assertEquals("ZAKU-A1B2", ProjectSetupConfig.generateProjectCode("Zakum", "a1b2"))

        val invalidName = ProjectSetupConfig(
            projectName = "A",
            projectCode = "AA-1234",
            backendTier = BackendTier.STARTER_GAS
        )
        assertEquals(OnboardingValidationError.PROJECT_NAME_REQUIRED, ProjectSetupConfig.validateCreateConfig(invalidName))

        val invalidHttpGas = ProjectSetupConfig(
            projectName = "Rig Bravo",
            projectCode = "RB-1234",
            backendTier = BackendTier.STARTER_GAS,
            gatewayUrl = "http://script.google.com/exec"
        )
        assertEquals(OnboardingValidationError.INVALID_HTTPS_URL, ProjectSetupConfig.validateCreateConfig(invalidHttpGas))

        val validOptionalGas = invalidHttpGas.copy(gatewayUrl = "")
        assertEquals(null, ProjectSetupConfig.validateCreateConfig(validOptionalGas))

        val validCloudflare = ProjectSetupConfig(
            projectName = "Rig Bravo",
            projectCode = "RB-1234",
            backendTier = BackendTier.GROWTH_CLOUDFLARE,
            gatewayUrl = "https://app.hsse.tech",
            clientId = "rig-bravo"
        )
        assertEquals(null, ProjectSetupConfig.validateCreateConfig(validCloudflare))

        assertEquals(
            OnboardingValidationError.HTTPS_URL_REQUIRED,
            ProjectSetupConfig.validateJoinConfig("RB-1234", BackendTier.STARTER_GAS, "", "")
        )
        assertEquals(
            OnboardingValidationError.INVALID_HTTPS_URL,
            ProjectSetupConfig.validateJoinConfig("RB-1234", BackendTier.GROWTH_CLOUDFLARE, "http://insecure.hsse.tech", "rig-bravo")
        )
        assertEquals(
            null,
            ProjectSetupConfig.validateJoinConfig("RB-1234", BackendTier.ENTERPRISE_FIREBASE, "", "")
        )
    }

    @Test
    fun onboarding_normalizationDeduplicatesLocationsCompaniesAndUsers() {
        val cfg = ProjectSetupConfig(
            projectName = "Offshore North",
            projectCode = "ON-1001",
            locations = listOf(" Main Gate ", "main gate", "Platform 04", " "),
            companies = listOf("PT Zakum", "pt zakum", "HSSE Tech"),
            users = listOf(
                OnboardingUserDraft("Rully", "rully@hsse.tech", "Lead HSE Inspector", "HSSE Tech"),
                OnboardingUserDraft("Rully Duplicate", "RULLY@hsse.tech", "Field PIC", "HSSE Tech"),
                OnboardingUserDraft("   ", "blank@hsse.tech")
            )
        )
        assertEquals(listOf("Main Gate", "Platform 04"), cfg.normalizedLocations())
        assertEquals(listOf("PT Zakum", "HSSE Tech"), cfg.normalizedCompanies())
        assertEquals(1, cfg.normalizedUsers().size)
        assertEquals("Rully", cfg.normalizedUsers().first().name)
    }

    @Test
    fun onboarding_localizationParityHasAllGetStartedKeysInIdAndEn() {
        val gsKeys = listOf(
            "gs_badge", "gs_welcome_title", "gs_welcome_subtitle",
            "gs_create_title", "gs_create_desc", "gs_join_title", "gs_join_desc",
            "gs_tier_road_title", "gs_tier_starter_short", "gs_tier_growth_short", "gs_tier_enterprise_short",
            "gs_skip_to_login", "gs_back_to_login", "gs_step_1_title", "gs_step_1_desc",
            "gs_step_2_title", "gs_step_2_desc", "gs_step_3_title", "gs_step_3_desc",
            "gs_project_name_label", "gs_project_name_hint", "gs_project_code_label", "gs_project_code_hint",
            "gs_code_copied", "gs_backend_tier_label",
            "gs_tier_starter_title", "gs_tier_starter_badge", "gs_tier_starter_desc",
            "gs_tier_growth_title", "gs_tier_growth_badge", "gs_tier_growth_desc",
            "gs_tier_enterprise_title", "gs_tier_enterprise_badge", "gs_tier_enterprise_desc",
            "gs_gas_url_label", "gs_gas_url_optional_hint", "gs_gas_url_required_hint",
            "gs_cf_url_label", "gs_cf_client_id_label", "gs_cf_client_id_hint", "gs_enterprise_note",
            "gs_locations_title", "gs_locations_hint", "gs_companies_title", "gs_companies_hint",
            "gs_quick_add", "gs_add_btn", "gs_users_title", "gs_user_name_hint", "gs_user_email_hint",
            "gs_user_role_label", "gs_user_company_label", "gs_add_user_btn", "gs_users_empty",
            "gs_summary_title", "gs_next_btn", "gs_finish_create_btn", "gs_finish_join_btn",
            "gs_join_subtitle", "gs_err_name_required", "gs_err_code_required",
            "gs_err_url_required", "gs_err_url_https", "gs_err_client_id",
            "gs_change_project", "gs_active_project_label", "gs_step_label",
            "gs_guide_db_label", "gs_guide_use_label", "gs_guide_steps_label",
            "gs_guide_starter_db", "gs_guide_starter_use", "gs_guide_starter_steps",
            "gs_guide_growth_db", "gs_guide_growth_use", "gs_guide_growth_steps",
            "gs_guide_enterprise_db", "gs_guide_enterprise_use", "gs_guide_enterprise_steps",
            "gs_empty_dropdown_note", "gs_db_selected_label",
            "gs_load_preset_btn", "gs_clear_all_btn", "gs_preset_loaded_note"
        )
        gsKeys.forEach { key ->
            val idVal = AppStrings.get(key, AppLanguage.ID)
            val enVal = AppStrings.get(key, AppLanguage.EN)
            assertNotEquals("Missing ID key: $key", key, idVal)
            assertNotEquals("Missing EN key: $key", key, enVal)
            assertTrue("Blank ID value: $key", idVal.isNotBlank())
            assertTrue("Blank EN value: $key", enVal.isNotBlank())
        }
    }

    @Test
    fun eobsFindingTypes_hasFiveCanonicalTypesAndSmartPositiveNegativeRules() {
        val types = com.example.data.EObsMasterSettings.DEFAULT_FINDING_TYPES
        assertEquals(
            listOf("Unsafe Action", "Unsafe Condition", "Nearmiss", "Safe Action", "Safe Condition"),
            types
        )

        assertTrue(com.example.data.EObsMasterSettings.isPositiveFindingType("Safe Action"))
        assertTrue(com.example.data.EObsMasterSettings.isPositiveFindingType("Safe Condition"))
        assertTrue(com.example.data.EObsMasterSettings.isPositiveFindingType("Positive Observation"))
        assertFalse(com.example.data.EObsMasterSettings.isNegativeFindingType("Safe Action"))
        assertFalse(com.example.data.EObsMasterSettings.isNegativeFindingType("Safe Condition"))

        assertTrue(com.example.data.EObsMasterSettings.isNegativeFindingType("Unsafe Action"))
        assertTrue(com.example.data.EObsMasterSettings.isNegativeFindingType("Unsafe Condition"))
        assertTrue(com.example.data.EObsMasterSettings.isNegativeFindingType("Nearmiss"))
        assertFalse(com.example.data.EObsMasterSettings.isPositiveFindingType("Unsafe Action"))
        assertFalse(com.example.data.EObsMasterSettings.isPositiveFindingType("Unsafe Condition"))
        assertFalse(com.example.data.EObsMasterSettings.isPositiveFindingType("Nearmiss"))

        val normalizedTypes = com.example.data.EObsMasterSettings.normalizeFindingTypes(
            listOf("Unsafe Act", "Unsafe Condition", "Near Miss", "Positive Observation")
        )
        assertTrue(normalizedTypes.contains("Safe Action"))
        assertTrue(normalizedTypes.contains("Safe Condition"))
        assertTrue(normalizedTypes.contains("Unsafe Action"))
        assertTrue(normalizedTypes.contains("Nearmiss"))

        val normalizedSev = com.example.data.EObsMasterSettings.normalizeNegativeSeverities(
            listOf("Minor", "Major", "Serious", "Positive Observation")
        )
        assertEquals(listOf("Minor", "Major", "Serious"), normalizedSev)

        assertEquals("Safe Condition", com.example.data.EObsMasterSettings.normalizeSingleFindingType("Safe Condition"))
        assertEquals("Safe Action", com.example.data.EObsMasterSettings.normalizeSingleFindingType("Positive Observation"))
        assertEquals("Unsafe Action", com.example.data.EObsMasterSettings.normalizeSingleFindingType("Unsafe Act"))
        assertEquals("Nearmiss", com.example.data.EObsMasterSettings.normalizeSingleFindingType("Near Miss"))
    }

    @Test
    fun eobsTrackerStats_treatsSafeActionAndSafeConditionAsPositive() {
        val sample = listOf(
            com.example.data.EObsObservationEntity(
                tenantKey = "gas:1",
                observationId = "OBS-S1",
                generalContractor = "HSSE Tech Operations",
                location = "Main Gate",
                typeOfFinding = "Safe Action",
                findingSeverity = "Positive",
                status = "Closed"
            ),
            com.example.data.EObsObservationEntity(
                tenantKey = "gas:1",
                observationId = "OBS-S2",
                generalContractor = "PT Main Contractor",
                location = "Workshop A",
                typeOfFinding = "Safe Condition",
                findingSeverity = "Positive",
                status = "Closed"
            ),
            com.example.data.EObsObservationEntity(
                tenantKey = "gas:1",
                observationId = "OBS-N1",
                generalContractor = "PT Main Contractor",
                location = "Platform 04",
                typeOfFinding = "Unsafe Action",
                findingSeverity = "Major",
                status = "Open"
            )
        )
        val stats = com.example.data.EObsTrackerStats.computeTrackerStats(sample)
        assertEquals(3, stats.totalRecords)
        assertEquals(2, stats.positiveCount)
        assertEquals(1, stats.totalNegative)
        assertEquals(1, stats.openCount)
    }

    @Test
    fun starterPreset_containsFiveUsersMatchedWithSuggestedCompanies() {
        val companies = ProjectSetupConfig.DEFAULT_SUGGESTED_COMPANIES
        val starterUsers = ProjectSetupConfig.DEFAULT_STARTER_USERS
        assertEquals(5, starterUsers.size)
        starterUsers.forEach { user ->
            assertTrue(
                "Starter user ${user.name} company ${user.company} must match DEFAULT_SUGGESTED_COMPANIES",
                companies.any { c -> com.example.data.EObsTrackerStats.isSameCompany(user.company, c) }
            )
        }
        assertTrue(GoogleAppsScriptSnippet.CODE_GS.contains("seedStarterUsersIfEmpty"))
    }

    @Test
    fun eobsShortCodes_andPersonMatcher_coverAllFiveFindingTypes() {
        assertEquals("SA", com.example.data.EObsTrackerStats.findingTypeShortCode("Safe Action"))
        assertEquals("SA", com.example.data.EObsTrackerStats.findingTypeShortCode("Positive Observation"))
        assertEquals("SC", com.example.data.EObsTrackerStats.findingTypeShortCode("Safe Condition"))
        assertEquals("UA", com.example.data.EObsTrackerStats.findingTypeShortCode("Unsafe Action"))
        assertEquals("UA", com.example.data.EObsTrackerStats.findingTypeShortCode("Unsafe Act"))
        assertEquals("UC", com.example.data.EObsTrackerStats.findingTypeShortCode("Unsafe Condition"))
        assertEquals("NM", com.example.data.EObsTrackerStats.findingTypeShortCode("Nearmiss"))
        assertEquals("NM", com.example.data.EObsTrackerStats.findingTypeShortCode("Near Miss"))

        assertTrue(com.example.data.EObsTrackerStats.isSamePerson("Ahmad Fauzi (HSE Lead)", "ahmad fauzi"))
        assertTrue(com.example.data.EObsTrackerStats.isSamePerson("Budi Santoso - PT Zakum", "Budi Santoso"))
        assertFalse(com.example.data.EObsTrackerStats.isSamePerson("Ahmad Fauzi", "Budi Santoso"))
    }

    @Test
    fun eobsSodWorkflow_enforcesPicTakeActionAndCreatorConfirmOrReopen() {
        val openObs = com.example.data.EObsObservationEntity(
            tenantKey = "gas:1",
            observationId = "OBS-500",
            typeOfFinding = "Unsafe Condition",
            status = "Open",
            reportedBy = "Rully Beriandi",
            assignedTo = "Ahmad Fauzi"
        )
        // Open: ONLY assigned PIC can Take Action
        assertTrue(com.example.data.EObsTrackerStats.canUserTakeEObsAction(openObs, "Ahmad Fauzi"))
        assertFalse(com.example.data.EObsTrackerStats.canUserTakeEObsAction(openObs, "Rully Beriandi"))
        assertFalse(com.example.data.EObsTrackerStats.canUserConfirmCloseEObs(openObs, "Rully Beriandi"))
        assertFalse(com.example.data.EObsTrackerStats.canUserReopenEObs(openObs, "Rully Beriandi"))

        // In Progress: ONLY creator can Confirm & Close or Reopen (PIC cannot self-close!)
        val inProgressObs = openObs.copy(status = "In Progress")
        assertFalse(com.example.data.EObsTrackerStats.canUserTakeEObsAction(inProgressObs, "Ahmad Fauzi"))
        assertFalse(com.example.data.EObsTrackerStats.canUserConfirmCloseEObs(inProgressObs, "Ahmad Fauzi"))
        assertFalse(com.example.data.EObsTrackerStats.canUserReopenEObs(inProgressObs, "Ahmad Fauzi"))
        assertTrue(com.example.data.EObsTrackerStats.canUserConfirmCloseEObs(inProgressObs, "Rully Beriandi"))
        assertTrue(com.example.data.EObsTrackerStats.canUserReopenEObs(inProgressObs, "Rully Beriandi"))

        // Closed negative observation: ONLY creator can Reopen; positive closed stays closed
        val closedObs = openObs.copy(status = "Closed")
        assertTrue(com.example.data.EObsTrackerStats.canUserReopenEObs(closedObs, "Rully Beriandi"))
        assertFalse(com.example.data.EObsTrackerStats.canUserReopenEObs(closedObs, "Ahmad Fauzi"))

        val positiveClosed = closedObs.copy(typeOfFinding = "Safe Action")
        assertFalse(com.example.data.EObsTrackerStats.canUserReopenEObs(positiveClosed, "Rully Beriandi"))
    }

    @Test
    fun activityFilterCriteria_supportsCustomDateRangeAndLocationCompany() {
        val criteria = ActivityFilterCriteria(
            dateRange = DateRangeFilter.CUSTOM,
            company = "PT Safety",
            location = "Rig Bravo",
            customStartDateMs = 1_000_000L,
            customEndDateMs = 2_000_000L
        )
        assertEquals(3, criteria.activeCount)
        assertTrue(
            criteria.matches(
                timestamp = 1_500_000L,
                users = listOf("Ahmad"),
                lsrTypes = "Working at Height",
                itemCompany = "PT Safety",
                itemLocation = "Rig Bravo"
            )
        )
        assertFalse(
            criteria.matches(
                timestamp = 2_500_000L,
                users = listOf("Ahmad"),
                lsrTypes = "Working at Height",
                itemCompany = "PT Safety",
                itemLocation = "Rig Bravo"
            )
        )
        assertFalse(
            criteria.matches(
                timestamp = 1_500_000L,
                users = listOf("Ahmad"),
                lsrTypes = "Working at Height",
                itemCompany = "PT Other",
                itemLocation = "Rig Bravo"
            )
        )
    }

    @Test
    fun appStrings_hasBilingualParityForSimplificationKeys() {
        val keys = listOf(
            "gs_switch_tier_title",
            "gs_switch_tier_desc",
            "filter_date_custom",
            "filter_date_pick_range",
            "choose_form_title",
            "choose_form_subtitle",
            "form_eobs_desc",
            "form_lsr_desc",
            "lsr_area_label",
            "lsr_company_label",
            "lsr_context_required_title",
            "lsr_context_required_desc",
            "lsr_pic_dropdown_label",
            "lsr_pic_dropdown_placeholder",
            "lsr_category_all",
            "lsr_submit_summary",
            "kpi_positive_obs",
            "sidebar_guide",
            "settings_cloud_gas_only",
            "settings_cloud_cf_only",
            "settings_cloud_fb_only"
        )
        keys.forEach { key ->
            val idVal = AppStrings.get(key, AppLanguage.ID)
            val enVal = AppStrings.get(key, AppLanguage.EN)
            assertNotEquals("Missing ID string for $key", key, idVal)
            assertNotEquals("Missing EN string for $key", key, enVal)
            assertFalse("ID string for $key must not mention lowerzakum", idVal.contains("lowerzakum", ignoreCase = true))
            assertFalse("EN string for $key must not mention lowerzakum", enVal.contains("lowerzakum", ignoreCase = true))
        }
    }

    @Test
    fun lsrRosterFilter_returnsOnlyUsersMatchingSelectedCompany() {
        val roster = listOf(
            com.example.data.TeamRosterMember(
                name = "Ahmad Fauzi",
                email = "ahmad@alpha.com",
                role = "Site Supervisor",
                department = "PT Alpha"
            ),
            com.example.data.TeamRosterMember(
                name = "Budi Santoso",
                email = "budi@beta.com",
                role = "Safety Officer",
                department = "PT. Beta Marine"
            ),
            com.example.data.TeamRosterMember(
                name = "Siti Aminah",
                email = "siti@alpha.com",
                role = "Field PIC",
                department = "Alpha"
            )
        )

        assertTrue(com.example.ui.LsrViewModel.filterRosterByCompany(roster, "").isEmpty())

        val alphaOnly = com.example.ui.LsrViewModel.filterRosterByCompany(roster, "PT Alpha")
        assertEquals(listOf("Ahmad Fauzi", "Siti Aminah"), alphaOnly.map { it.name })

        val betaOnly = com.example.ui.LsrViewModel.filterRosterByCompany(roster, "Beta Marine")
        assertEquals(listOf("Budi Santoso"), betaOnly.map { it.name })
    }

    @Test
    fun eobsNormalizeLh3Url_convertsDriveAndApiUrlsAndPreservesVaultPaths() {
        val expected = "https://lh3.googleusercontent.com/d/1AbCdEfGhIjKlMnOpQrStUv"
        assertEquals(expected, com.example.data.EObsRepository.normalizeLh3Url("https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUv/view"))
        assertEquals(expected, com.example.data.EObsRepository.normalizeLh3Url("https://drive.google.com/open?id=1AbCdEfGhIjKlMnOpQrStUv"))
        assertEquals(expected, com.example.data.EObsRepository.normalizeLh3Url("/api/img?id=1AbCdEfGhIjKlMnOpQrStUv"))
        assertEquals(expected, com.example.data.EObsRepository.normalizeLh3Url("1AbCdEfGhIjKlMnOpQrStUv"))
        assertEquals(expected, com.example.data.EObsRepository.normalizeLh3Url(expected))
        assertEquals("/data/user/0/com.lowerzakum.lsr/files/evidence_vault/photo.jpg", com.example.data.EObsRepository.normalizeLh3Url("/data/user/0/com.lowerzakum.lsr/files/evidence_vault/photo.jpg"))
        assertEquals("file:///data/user/0/com.lowerzakum.lsr/files/evidence_vault/photo.jpg", com.example.data.EObsRepository.normalizeLh3Url("file:///data/user/0/com.lowerzakum.lsr/files/evidence_vault/photo.jpg"))
        assertEquals("", com.example.data.EObsRepository.normalizeLh3Url("   "))
    }

    @Test
    fun appStrings_hasBilingualParityForProfilePhotoAndDropdownFilterKeys() {
        val keys = listOf(
            "change_photo_btn",
            "filter_dropdown_all",
            "photo_optional_badge",
            "lsr_add_photo_optional",
            "remove_photo_btn",
            "logged_in_badge",
            "not_logged_in_title",
            "settings_profile_desc",
            "profile_subtitle"
        )
        keys.forEach { key ->
            val idVal = AppStrings.get(key, AppLanguage.ID)
            val enVal = AppStrings.get(key, AppLanguage.EN)
            assertNotEquals("Missing ID string for $key", key, idVal)
            assertNotEquals("Missing EN string for $key", key, enVal)
            assertTrue("Empty ID string for $key", idVal.isNotBlank())
            assertTrue("Empty EN string for $key", enVal.isNotBlank())
            assertFalse("ID string for $key must not mention Firebase", idVal.contains("Firebase", ignoreCase = true))
            assertFalse("EN string for $key must not mention Firebase", enVal.contains("Firebase", ignoreCase = true))
        }
    }
}
