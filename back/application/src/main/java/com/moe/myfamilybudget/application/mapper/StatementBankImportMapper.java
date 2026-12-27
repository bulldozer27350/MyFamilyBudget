package com.moe.myfamilybudget.application.mapper;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.moe.myfamilybudget.api.model.BankTransactionSplitDto;
import com.moe.myfamilybudget.domain.bankpointage.model.AutoMatchResultModel;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportSummaryModel;
import com.moe.myfamilybudget.domain.treasury.model.ChargeModel;
import com.moe.myfamilybudget.domain.treasury.model.IncomeModel;
import com.moe.myfamilybudget.domain.treasury.model.OneOffExpenseModel;
import com.moe.myfamilybudget.domain.bankpointage.model.PendingImportSummaryModel;
import com.moe.myfamilybudget.domain.retirement.model.RetirementModel;
import com.moe.myfamilybudget.application.factory.TreasuryImportEligibilityFactory;
import com.moe.myfamilybudget.application.settings.SettingsView;

/**
 * Mapper responsible for converting between OpenAPI DTOs / Request Maps
 * and internal domain BankImportModel records.
 */
@Component
public class StatementBankImportMapper {

    private static final Logger LOG = LoggerFactory.getLogger(StatementBankImportMapper.class);

    public Map<String, Object> toBankImportResponseMap(BankImportModel model) {
        return toBankImportResponseMap(model, Collections.emptyMap(), Collections.emptyMap());
    }

    /**
     * CPT-12A (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 5) : variante
     * exposant {@code accountId} en lecture seule sur chaque transaction et opération en attente, à
     * partir de correspondances id -> accountId calculées par l'appelant ({@code AccountStore#findAll}
     * + {@code BankReader#findTransactionsByAccount}/{@code findPendingOperationsByAccount}) —
     * {@link BankImportModel} ne porte pas lui-même cette notion (même principe que CPT-04B/CPT-09, le
     * compte reste hors du modèle, porté par la seule colonne). Un identifiant absent de l'une des deux
     * correspondances ne pose pas {@code accountId} (comportement identique à {@link #toBankImportResponseMap(BankImportModel)}).
     */
    public Map<String, Object> toBankImportResponseMap(BankImportModel model,
            Map<String, String> transactionAccountIds, Map<String, String> pendingOperationAccountIds) {
        if (model == null) return Collections.emptyMap();
        Map<String, String> safeTransactionAccountIds = transactionAccountIds != null ? transactionAccountIds : Collections.emptyMap();
        Map<String, String> safePendingOperationAccountIds = pendingOperationAccountIds != null ? pendingOperationAccountIds : Collections.emptyMap();
        Map<String, Object> res = new HashMap<>();

        res.put("columnMapping", toColumnMappingMap(model.columnMapping()));
        res.put("categories", model.categories() != null ? model.categories().stream().map(this::toCategoryMap).collect(Collectors.toList()) : Collections.emptyList());
        res.put("rules", model.rules() != null ? model.rules().stream().map(this::toRuleMap).collect(Collectors.toList()) : Collections.emptyList());
        res.put("transactions", model.transactions() != null ? model.transactions().stream()
                .map(t -> toTransactionMap(t, safeTransactionAccountIds.get(t.id())))
                .collect(Collectors.toList()) : Collections.emptyList());
        res.put("pendingOperations", model.pendingOperations() != null ? model.pendingOperations().stream()
                .map(p -> toPendingOperationMap(p, null, safePendingOperationAccountIds.get(p.id())))
                .collect(Collectors.toList()) : Collections.emptyList());

        return res;
    }

    public Map<String, Object> toColumnMappingMap(BankImportModel.BankColumnMappingModel model) {
        if (model == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("delimiter", model.delimiter());
        map.put("dateFormat", model.dateFormat());
        map.put("hasHeader", model.hasHeader());
        map.put("dateCol", model.dateCol());
        map.put("labelCol", model.labelCol());
        map.put("typeCol", model.typeCol());
        map.put("amountCol", model.amountCol());
        return map;
    }

    public BankImportModel.BankColumnMappingModel toColumnMappingModel(Map<String, Object> map) {
        if (map == null) return new BankImportModel.BankColumnMappingModel(";", "DD/MM/YYYY", true, null, null, null, null);
        String delimiter = (String) map.getOrDefault("delimiter", ";");
        String dateFormat = (String) map.getOrDefault("dateFormat", "DD/MM/YYYY");
        Boolean hasHeader = map.containsKey("hasHeader") ? (Boolean) map.get("hasHeader") : true;

        Integer dateCol = toInteger(map.get("dateCol"));
        Integer labelCol = toInteger(map.get("labelCol"));
        Integer typeCol = toInteger(map.get("typeCol"));
        Integer amountCol = toInteger(map.get("amountCol"));

        return new BankImportModel.BankColumnMappingModel(delimiter, dateFormat, hasHeader, dateCol, labelCol, typeCol, amountCol);
    }

    public Map<String, Object> toCategoryMap(BankImportModel.CategoryModel model) {
        if (model == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("id", model.id());
        map.put("label", model.label());
        map.put("kind", model.kind());
        map.put("compressible", model.compressible());
        return map;
    }

    public BankImportModel.CategoryModel toCategoryModel(Map<String, Object> map) {
        if (map == null) return new BankImportModel.CategoryModel(null, "");
        String id = (String) map.get("id");
        String label = (String) map.getOrDefault("label", "");
        String kind = (String) map.getOrDefault("kind", "Dépense");
        String compressible = (String) map.getOrDefault("compressible", "Non");
        return new BankImportModel.CategoryModel(id, label, kind, compressible);
    }

    public Map<String, Object> toRuleMap(BankImportModel.BankImportRuleModel model) {
        if (model == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("id", model.id());
        map.put("matchText", model.matchText());
        map.put("categoryId", model.categoryId());
        return map;
    }

    public BankImportModel.BankImportRuleModel toRuleModel(Map<String, Object> map) {
        if (map == null) return new BankImportModel.BankImportRuleModel(null, "", "");
        String id = (String) map.get("id");
        String matchText = (String) map.getOrDefault("matchText", "");
        String categoryId = (String) map.getOrDefault("categoryId", "");
        return new BankImportModel.BankImportRuleModel(id, matchText, categoryId);
    }

    public Map<String, Object> toTransactionMap(BankImportModel.BankTransactionModel model) {
        return toTransactionMap(model, null);
    }

    /**
     * CPT-12A (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 5) : variante
     * exposant {@code accountId} en lecture seule, fourni par l'appelant (voir
     * {@link #toBankImportResponseMap(BankImportModel, Map, Map)}). {@code accountId} absent (ou
     * {@code null}) : champ non posé, comportement identique à {@link #toTransactionMap(BankImportModel.BankTransactionModel)}.
     */
    public Map<String, Object> toTransactionMap(BankImportModel.BankTransactionModel model, String accountId) {
        if (model == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("id", model.id());
        map.put("date", model.date());
        map.put("label", model.label());
        map.put("type", model.type());
        map.put("amount", model.amount());
        map.put("categoryId", model.categoryId());
        if (model.splits() != null && !model.splits().isEmpty()) {
            map.put("splits", model.splits().stream().map(this::toSplitMap).collect(Collectors.toList()));
        } else {
            map.put("splits", Collections.emptyList());
        }
        // CPT-09 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4)
        map.put("comment", model.comment());
        // CPT-12A (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 5)
        if (accountId != null) {
            map.put("accountId", accountId);
        }
        return map;
    }

    public Map<String, Object> toSplitMap(BankImportModel.BankTransactionSplitModel model) {
        if (model == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("id", model.id());
        map.put("categoryId", model.categoryId());
        map.put("amount", model.amount());
        map.put("label", model.label());
        return map;
    }

    public BankImportModel.BankTransactionSplitModel toSplitModel(BankTransactionSplitDto item) {
        if (item == null) return new BankImportModel.BankTransactionSplitModel(null, "", BigDecimal.ZERO, "");
        String id = item.getId();
        String categoryId = item.getCategoryId();
        BigDecimal amount = item.getAmount();
        String label = item.getLabel();
        return new BankImportModel.BankTransactionSplitModel(id, categoryId, amount, label);
    }

    public List<BankImportModel.BankTransactionSplitModel> toSplitList(List<BankTransactionSplitDto> body) {
            return body.stream()
                    .map(item -> toSplitModel(item))
                    .collect(Collectors.toList());
    }

    /**
     * R-83 (SILO-314) : variante de {@link #toSplitModel(BankTransactionSplitDto)} à partir d'une
     * {@code Map}, pour le cas d'usage {@code BankPointageUseCase} (sans dépendance au DTO OpenAPI).
     */
    public BankImportModel.BankTransactionSplitModel toSplitModel(Map<String, Object> map) {
        if (map == null) return new BankImportModel.BankTransactionSplitModel(null, "", BigDecimal.ZERO, "");
        String id = (String) map.get("id");
        String categoryId = (String) map.getOrDefault("categoryId", "");
        BigDecimal amount = toBigDecimal(map.get("amount"));
        String label = (String) map.getOrDefault("label", "");
        return new BankImportModel.BankTransactionSplitModel(id, categoryId, amount, label);
    }

    /** R-83 (SILO-314) : variante {@code Map} de {@link #toSplitList(List)}. */
    public List<BankImportModel.BankTransactionSplitModel> toSplitModelList(List<Map<String, Object>> maps) {
        if (maps == null) return Collections.emptyList();
        return maps.stream().map(this::toSplitModel).collect(Collectors.toList());
    }

    public BankImportModel.BankTransactionModel toTransactionModel(Map<String, Object> map) {
        if (map == null) return new BankImportModel.BankTransactionModel(null, "", "", "", BigDecimal.ZERO, "");
        String id = (String) map.get("id");
        String date = (String) map.getOrDefault("date", "");
        String label = (String) map.getOrDefault("label", "");
        String type = (String) map.getOrDefault("type", "");
        BigDecimal amount = toBigDecimal(map.get("amount"));
        String categoryId = (String) map.getOrDefault("categoryId", "");
        // CPT-09 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4)
        String comment = (String) map.getOrDefault("comment", "");

        List<BankImportModel.BankTransactionSplitModel> splits = Collections.emptyList();
        if (map.get("splits") instanceof List<?> list) {
            splits = list.stream().filter(item -> item instanceof Map).map(item -> {
                @SuppressWarnings("unchecked")
                Map<String, Object> sMap = (Map<String, Object>) item;
                String sid = (String) sMap.get("id");
                String scatId = (String) sMap.getOrDefault("categoryId", "");
                BigDecimal samt = toBigDecimal(sMap.get("amount"));
                String slabel = (String) sMap.getOrDefault("label", "");
                return new BankImportModel.BankTransactionSplitModel(sid, scatId, samt, slabel);
            }).collect(Collectors.toList());
        }

        return new BankImportModel.BankTransactionModel(id, date, label, type, amount, categoryId, splits, comment);
    }

    public Map<String, Object> toPendingOperationMap(BankImportModel.PendingOperationModel model) {
        return toPendingOperationMap(model, null, null);
    }

    /**
     * PROV-20 (voir doc/architecture/29-backlog-import-previsions-operations-en-cours.md) : variante
     * de {@link #toPendingOperationMap(BankImportModel.PendingOperationModel)} exposant, en plus, les
     * deux indicateurs calcules a la volee pour une operation {@code origin = "treasury-import"}
     * ({@code sourceChargeModified}, {@code sourceChargeDeleted} — voir
     * {@link TreasuryImportEligibilityFactory#isSourceChargeModified} et
     * {@link TreasuryImportEligibilityFactory#isSourceChargeDeleted}).
     *
     * <p>{@code charges} est l'etat courant des charges de Tresorerie. Passer {@code null} (comme le
     * fait {@link #toPendingOperationMap(BankImportModel.PendingOperationModel)}) omet les deux
     * champs : c'est le cas des appelants qui ne disposent pas de ce contexte (resume d'import
     * PROV-19, candidats de doublon PROV CB) et pour lesquels l'indicateur n'aurait pas de sens.
     * Seule la reponse REST existante des operations en cours ({@code GET /pending-operations}, voir
     * {@link #toPendingOperationsResponseMap}) passe effectivement la liste des charges.
     */
    public Map<String, Object> toPendingOperationMap(BankImportModel.PendingOperationModel model, List<ChargeModel> charges) {
        return toPendingOperationMap(model, charges, null);
    }

    /**
     * CPT-12A (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 5) : variante
     * exposant, en plus, {@code accountId} en lecture seule, fourni par l'appelant (voir
     * {@link #toBankImportResponseMap(BankImportModel, Map, Map)}). {@code accountId} absent (ou
     * {@code null}) : champ non posé, comportement identique à
     * {@link #toPendingOperationMap(BankImportModel.PendingOperationModel, List)}.
     */
    public Map<String, Object> toPendingOperationMap(BankImportModel.PendingOperationModel model, List<ChargeModel> charges, String accountId) {
        if (model == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("id", model.id());
        map.put("date", model.date());
        map.put("expectedDate", model.expectedDate());
        map.put("type", model.type());
        map.put("refNumber", model.refNumber());
        map.put("label", model.label());
        map.put("amount", model.amount());
        map.put("categoryId", model.categoryId());
        map.put("budgetLineId", model.budgetLineId());
        // PROV-16 : expose en lecture seule (PROV-19 est le seul endpoint a positionner "treasury-import").
        map.put("origin", model.origin());
        map.put("status", model.status());
        map.put("linkedTxId", model.linkedTxId());
        map.put("clearedDate", model.clearedDate());
        map.put("notes", model.notes());
        if (model.splits() != null && !model.splits().isEmpty()) {
            map.put("splits", model.splits().stream().map(this::toSplitMap).collect(Collectors.toList()));
        } else {
            map.put("splits", Collections.emptyList());
        }
        if (charges != null) {
            map.put("sourceChargeModified", TreasuryImportEligibilityFactory.isSourceChargeModified(model, charges));
            map.put("sourceChargeDeleted", TreasuryImportEligibilityFactory.isSourceChargeDeleted(model, charges));
        }
        // CPT-12A (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 5)
        if (accountId != null) {
            map.put("accountId", accountId);
        }
        return map;
    }

    public BankImportModel.PendingOperationModel toPendingOperationModel(Map<String, Object> map) {
        if (map == null) return new BankImportModel.PendingOperationModel(null, "", "", "cb", "", "", BigDecimal.ZERO, "", "pending", null, null, "", Collections.emptyList(), "");
        String id = (String) map.get("id");
        String date = (String) map.getOrDefault("date", "");
        String expectedDate = (String) map.getOrDefault("expectedDate", date);
        String type = (String) map.getOrDefault("type", "cb");
        String refNumber = (String) map.getOrDefault("refNumber", "");
        String label = (String) map.getOrDefault("label", "");
        BigDecimal amount = toBigDecimal(map.get("amount"));
        String categoryId = (String) map.getOrDefault("categoryId", "");
        String budgetLineId = (String) map.getOrDefault("budgetLineId", "");
        String status = (String) map.getOrDefault("status", "pending");
        String linkedTxId = (String) map.get("linkedTxId");
        String clearedDate = (String) map.get("clearedDate");
        String notes = (String) map.getOrDefault("notes", "");
        List<BankImportModel.BankTransactionSplitModel> splits = Collections.emptyList();
        if (map.get("splits") instanceof List<?> list) {
            splits = list.stream().filter(item -> item instanceof Map).map(item -> {
                @SuppressWarnings("unchecked")
                Map<String, Object> sMap = (Map<String, Object>) item;
                String sid = (String) sMap.get("id");
                String scatId = (String) sMap.getOrDefault("categoryId", "");
                BigDecimal samt = toBigDecimal(sMap.get("amount"));
                String slabel = (String) sMap.getOrDefault("label", "");
                return new BankImportModel.BankTransactionSplitModel(sid, scatId, samt, slabel);
            }).collect(Collectors.toList());
        }
        return new BankImportModel.PendingOperationModel(id, date, expectedDate, type, refNumber, label, amount, categoryId, status, linkedTxId, clearedDate, notes, splits, budgetLineId);
    }

    public Map<String, Object> toImportSummaryMap(BankImportSummaryModel summary) {
        if (summary == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("imported", summary.imported());
        map.put("duplicates", summary.duplicates());
        map.put("autoCategorized", summary.autoCategorized());
        map.put("ignoredDuplicates", summary.ignoredDuplicates() != null ? summary.ignoredDuplicates().stream().map(this::toTransactionMap).collect(Collectors.toList()) : Collections.emptyList());
        return map;
    }

    public Map<String, Object> toPendingImportSummaryMap(PendingImportSummaryModel summary) {
        if (summary == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("imported", summary.imported());
        map.put("duplicates", summary.duplicates());
        map.put("autoCategorized", summary.autoCategorized());
        map.put("ignoredDuplicates", summary.ignoredDuplicates() != null ? summary.ignoredDuplicates().stream().map(this::toPendingOperationMap).collect(Collectors.toList()) : Collections.emptyList());
        map.put("firstOpDate", summary.firstOpDate());
        map.put("duplicateCandidates", summary.duplicateCandidates() != null
                ? summary.duplicateCandidates().stream().map(dc -> Map.of(
                        "incomingOp", toPendingOperationMap(dc.incomingOp()),
                        "matchingManualOps", dc.matchingManualOps() != null
                                ? dc.matchingManualOps().stream().map(this::toPendingOperationMap).collect(Collectors.toList())
                                : Collections.emptyList()
                )).collect(Collectors.toList())
                : Collections.emptyList());
        return map;
    }

    public Map<String, Object> toAutoMatchResultMap(AutoMatchResultModel result) {
        if (result == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("matchCount", result.matchCount());
        map.put("needsReviewCount", result.needsReviewCount());
        map.put("updatedOperations", result.updatedOperations() != null ? result.updatedOperations().stream().map(this::toPendingOperationMap).collect(Collectors.toList()) : Collections.emptyList());
        return map;
    }

    /**
     * SILO-114 : plus de {@code BudgetDataModel} ; l'appelant fournit les fragments lus chez leurs
     * propriétaires. Contrat REST inchangé : le bloc {@code settings} est celui du modèle de paramètres, avec
     * {@code pass2026} et {@code passGrowthRate} à {@code null} comme avant.
     */
    public Map<String, Object> toPendingOperationsResponseMap(
            BankImportModel bankImport,
            List<ChargeModel> charges,
            List<IncomeModel> incomes,
            List<OneOffExpenseModel> oneoff,
            SettingsView settings) {
        return toPendingOperationsResponseMap(bankImport, charges, incomes, oneoff, settings,
                Collections.emptyMap(), Collections.emptyMap());
    }

    /**
     * CPT-12A (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 5) : variante
     * de {@code GET /pending-operations} exposant {@code accountId} en lecture seule, même principe que
     * {@link #toBankImportResponseMap(BankImportModel, Map, Map)}. C'est ce modèle de lecture que
     * consomme la vue Pointage (CPT-12B).
     */
    public Map<String, Object> toPendingOperationsResponseMap(
            BankImportModel bankImport,
            List<ChargeModel> charges,
            List<IncomeModel> incomes,
            List<OneOffExpenseModel> oneoff,
            SettingsView settings,
            Map<String, String> transactionAccountIds,
            Map<String, String> pendingOperationAccountIds) {
        if (bankImport == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();

        // PROV-20 : charges passees ici (jamais null, meme vide) pour exposer sourceChargeModified/
        // sourceChargeDeleted sur les operations origin = "treasury-import" (voir
        // toPendingOperationMap(model, charges) : null y signifie "contexte absent", pas "aucune charge").
        List<ChargeModel> chargesForIndicators = charges != null ? charges : Collections.emptyList();
        map.put("pendingOperations", bankImport.pendingOperations() != null
                ? bankImport.pendingOperations().stream()
                        .map(op -> toPendingOperationMap(op, chargesForIndicators, pendingOperationAccountIds.get(op.id())))
                        .collect(Collectors.toList())
                : Collections.emptyList());

        map.put("transactions", bankImport.transactions() != null
                ? bankImport.transactions().stream()
                        .map(t -> toTransactionMap(t, transactionAccountIds.get(t.id())))
                        .collect(Collectors.toList())
                : Collections.emptyList());

        map.put("categories", bankImport.categories() != null
                ? bankImport.categories().stream().map(this::toCategoryMap).collect(Collectors.toList())
                : Collections.emptyList());

        map.put("rules", bankImport.rules() != null
                ? bankImport.rules().stream().map(this::toRuleMap).collect(Collectors.toList())
                : Collections.emptyList());

        map.put("charges", charges != null
                ? charges.stream().map(this::toChargeMap).collect(Collectors.toList())
                : Collections.emptyList());

        map.put("incomes", incomes != null
                ? incomes.stream().map(this::toIncomeMap).collect(Collectors.toList())
                : Collections.emptyList());

        map.put("oneoff", oneoff != null
                ? oneoff.stream().map(this::toOneOffMap).collect(Collectors.toList())
                : Collections.emptyList());

        map.put("settings", settings != null ? toSettingsMap(settings, null) : Collections.emptyMap());

        return map;
    }

    public Map<String, Object> toChargeMap(ChargeModel c) {
        if (c == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("id", c.id());
        map.put("label", c.label());
        map.put("monthly", c.monthly());
        map.put("start", c.start());
        map.put("end", c.end());
        map.put("growthRate", c.growthRate());
        map.put("categoryId", c.categoryId());
        map.put("notes", c.notes());
        map.put("dueMonths", c.dueMonths() != null ? c.dueMonths() : Collections.emptyList());
        map.put("amountPerOccurrence", c.getAmountPerDueOccurrence());
        return map;
    }

    public Map<String, Object> toIncomeMap(IncomeModel i) {
        if (i == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("id", i.id());
        map.put("label", i.label());
        map.put("monthly", i.monthly());
        map.put("start", i.start());
        map.put("end", i.end());
        map.put("growthRate", i.growthRate());
        map.put("categoryId", i.categoryId());
        map.put("notes", i.notes());
        return map;
    }

    public Map<String, Object> toOneOffMap(OneOffExpenseModel o) {
        if (o == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("id", o.id());
        map.put("label", o.label());
        map.put("date", o.date());
        map.put("amount", o.amount());
        map.put("notes", o.notes());
        return map;
    }

    public Map<String, Object> toSettingsMap(SettingsView s, RetirementModel retirement) {
        if (s == null) return Collections.emptyMap();
        Map<String, Object> map = new HashMap<>();
        map.put("birthYear", s.birthYear());
        map.put("retireAge", s.retireAge());
        map.put("simulateUntilAge", s.simulateUntilAge());
        map.put("inflationRate", s.inflationRate());
        map.put("pivotDate", s.pivotDate());
        map.put("pivotMode", s.pivotMode());
        map.put("startBalance", s.startBalance());
        map.put("childExitAge", s.childExitAge());
        map.put("taxAbattement", s.taxAbattement());
        // SET-040 : relus depuis la retraite, seule propriétaire de ces valeurs.
        map.put("pass2026", retirement != null ? retirement.pass2026() : null);
        map.put("passGrowthRate", retirement != null ? retirement.passGrowthRate() : null);
        map.put("sweepEnabled", s.sweepEnabled());
        map.put("cashCeiling", s.cashCeiling());
        map.put("cashFloor", s.cashFloor());
        map.put("cashAlertThreshold", s.cashAlertThreshold());
        return map;
    }

    private Integer toInteger(Object obj) {
        if (obj == null) return null;
        if (obj instanceof Number num) return num.intValue();
        try {
            return Integer.parseInt(obj.toString());
        } catch (Exception e) {
            LOG.warn("Champ entier illisible dans le relevé bancaire importé, ignoré : '{}'", obj, e);
            return null;
        }
    }

    private BigDecimal toBigDecimal(Object obj) {
        if (obj == null) return BigDecimal.ZERO;
        if (obj instanceof BigDecimal bd) return bd;
        if (obj instanceof Number num) return BigDecimal.valueOf(num.doubleValue());
        try {
            return new BigDecimal(obj.toString());
        } catch (Exception e) {
            LOG.warn("Montant illisible dans le relevé bancaire importé, 0 utilisé : '{}'", obj, e);
            return BigDecimal.ZERO;
        }
    }
}
