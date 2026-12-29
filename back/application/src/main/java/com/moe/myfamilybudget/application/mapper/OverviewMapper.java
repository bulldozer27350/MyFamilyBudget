package com.moe.myfamilybudget.application.mapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.moe.myfamilybudget.application.factory.PatrimoineTransferConverter;
import com.moe.myfamilybudget.api.model.AccountDto;
import com.moe.myfamilybudget.api.model.AssetCategoryDto;
import com.moe.myfamilybudget.api.model.BankColumnMappingDto;
import com.moe.myfamilybudget.api.model.BankImportCategoryDto;
import com.moe.myfamilybudget.api.model.BankImportDto;
import com.moe.myfamilybudget.api.model.BankImportMatchingDto;
import com.moe.myfamilybudget.api.model.BankImportMatchingLinkDto;
import com.moe.myfamilybudget.api.model.BankImportRuleDto;
import com.moe.myfamilybudget.api.model.BankTransactionDto;
import com.moe.myfamilybudget.api.model.BankTransactionSplitDto;
import com.moe.myfamilybudget.api.model.BudgetDataDto;
import com.moe.myfamilybudget.api.model.CashflowYearDto;
import com.moe.myfamilybudget.api.model.ChargeDto;
import com.moe.myfamilybudget.api.model.IncomeDto;
import com.moe.myfamilybudget.api.model.LoanDto;
import com.moe.myfamilybudget.api.model.OneOffExpenseDto;
import com.moe.myfamilybudget.api.model.OverviewResponseDto;
import com.moe.myfamilybudget.api.model.PatrimoinePerPlacementDto;
import com.moe.myfamilybudget.api.model.PatrimoineProjectionsDto;
import com.moe.myfamilybudget.api.model.PatrimoineYearDto;
import com.moe.myfamilybudget.api.model.PendingOperationDto;
import com.moe.myfamilybudget.api.model.PlacementDto;
import com.moe.myfamilybudget.api.model.PlacementHistoryEntryDto;
import com.moe.myfamilybudget.api.model.RealEstateDto;
import com.moe.myfamilybudget.api.model.RetirementDto;
import com.moe.myfamilybudget.api.model.RetirementPersonDto;
import com.moe.myfamilybudget.api.model.SalaryHistoryDto;
import com.moe.myfamilybudget.api.model.SettingsDto;
import com.moe.myfamilybudget.api.model.TaxActualOverrideDto;
import com.moe.myfamilybudget.api.model.TaxBracketDto;
import com.moe.myfamilybudget.api.model.TaxChildDto;
import com.moe.myfamilybudget.api.model.TaxRateOverrideDto;
import com.moe.myfamilybudget.api.model.TransferDto;
import com.moe.myfamilybudget.api.model.ObjectifDto;
import com.moe.myfamilybudget.api.model.ObjectifAllocationDto;
import com.moe.myfamilybudget.api.model.TripleAmountDto;
import com.moe.myfamilybudget.api.model.VariableIncomeDto;
import com.moe.myfamilybudget.api.model.VariableOverrideDto;
import com.moe.myfamilybudget.domain.goals.calculation.ObjectifsParameters;
import com.moe.myfamilybudget.domain.wealth.model.AssetCategoryModel;
import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.retirement.model.RetirementSettingsModel;
import com.moe.myfamilybudget.domain.tax.model.TaxSettingsModel;
import com.moe.myfamilybudget.domain.treasury.model.TresorerieSettingsModel;
import com.moe.myfamilybudget.domain.settings.model.EconomicAssumptionsModel;
import com.moe.myfamilybudget.domain.settings.model.SimulationSettingsModel;
import com.moe.myfamilybudget.domain.treasury.model.CashflowYearModel;
import com.moe.myfamilybudget.domain.treasury.model.ChargeModel;
import com.moe.myfamilybudget.domain.treasury.model.IncomeModel;
import com.moe.myfamilybudget.domain.credit.model.LoanModel;
import com.moe.myfamilybudget.domain.treasury.model.OneOffExpenseModel;
import com.moe.myfamilybudget.application.usecase.overview.OverviewCashflowYearModel;
import com.moe.myfamilybudget.application.usecase.overview.OverviewPatrimoinePerPlacementModel;
import com.moe.myfamilybudget.application.usecase.overview.OverviewPatrimoineProjectionsModel;
import com.moe.myfamilybudget.application.usecase.overview.OverviewPatrimoineYearModel;
import com.moe.myfamilybudget.application.usecase.overview.OverviewResultModel;
import com.moe.myfamilybudget.application.usecase.overview.OverviewTripleAmountModel;
import com.moe.myfamilybudget.domain.wealth.model.PatrimoinePerPlacementModel;
import com.moe.myfamilybudget.domain.wealth.model.PatrimoineProjectionsModel;
import com.moe.myfamilybudget.domain.wealth.model.PatrimoineYearModel;
import com.moe.myfamilybudget.domain.wealth.model.PlacementModel;
import com.moe.myfamilybudget.domain.wealth.model.PlacementHistoryEntryModel;
import com.moe.myfamilybudget.domain.wealth.model.RealEstateModel;
import com.moe.myfamilybudget.domain.retirement.model.RetirementModel;
import com.moe.myfamilybudget.application.settings.SettingsView;
import com.moe.myfamilybudget.domain.tax.model.TaxActualOverrideModel;
import com.moe.myfamilybudget.domain.tax.model.TaxBracketModel;
import com.moe.myfamilybudget.domain.tax.model.TaxChildModel;
import com.moe.myfamilybudget.domain.tax.model.TaxRateOverrideModel;
import com.moe.myfamilybudget.domain.treasury.model.TransferModel;
import com.moe.myfamilybudget.domain.goals.model.ObjectifModel;
import com.moe.myfamilybudget.domain.goals.model.ObjectifAllocationModel;
import com.moe.myfamilybudget.domain.treasury.model.TripleAmountModel;
import com.moe.myfamilybudget.domain.treasury.model.VariableIncomeModel;
import com.moe.myfamilybudget.domain.treasury.model.VariableOverrideModel;

@Component
public class OverviewMapper {

    /**
     * SILO-119 (lot B2) : décompose un budget importé en fragments, un par silo (les paramètres de
     * {@code settings} sont répartis chez leurs propriétaires). Un corps {@code null} donne des fragments
     * vides et sans paramètres.
     */
    public BudgetSnapshotFragments toSnapshotFragments(BudgetDataDto dto) {
        if (dto == null) {
            return new BudgetSnapshotFragments(null, null, null, List.of(), List.of(), List.of(), List.of(), null,
                    List.of(), List.of(), List.of(), List.of(), List.of(), null, null, List.of(), List.of(),
                    List.of(), List.of(), List.of(), List.of(), null, ObjectifsParameters.defaults());
        }

        SettingsDto settingsDto = dto.getSettings();
        List<TransferModel> transfers = dto.getTransfers() != null
                ? dto.getTransfers().stream().map(this::toTransferModel).collect(Collectors.toList())
                : List.of();

        return new BudgetSnapshotFragments(
                settingsDto != null
                        ? new RetirementSettingsModel(settingsDto.getBirthYear(), settingsDto.getRetireAge())
                        : null,
                withLegacyPassFallback(toRetirementModel(dto.getRetirement()), dto.getSettings()),
                settingsDto != null
                        ? new TaxSettingsModel(settingsDto.getChildExitAge(), settingsDto.getTaxAbattement())
                        : null,
                mapList(dto.getTaxChildren(), this::toTaxChildModel),
                mapList(dto.getTaxBrackets(), this::toTaxBracketModel),
                mapList(dto.getTaxRateOverrides(), this::toTaxRateOverrideModel),
                mapList(dto.getTaxActualOverrides(), this::toTaxActualOverrideModel),
                settingsDto != null
                        ? new TresorerieSettingsModel(settingsDto.getPivotDate(), settingsDto.getPivotMode(),
                                settingsDto.getStartBalance(), settingsDto.getSweepEnabled(),
                                settingsDto.getCashCeiling(), settingsDto.getCashFloor(),
                                settingsDto.getCashAlertThreshold())
                        : null,
                mapList(dto.getIncomes(), this::toIncomeModel),
                mapList(dto.getCharges(), this::toChargeModel),
                mapList(dto.getOneoff(), this::toOneOffExpenseModel),
                mapList(dto.getVariableIncomes(), this::toVariableIncomeModel),
                mapList(dto.getVariableOverrides(), this::toVariableOverrideModel),
                settingsDto != null ? new SimulationSettingsModel(settingsDto.getSimulateUntilAge()) : null,
                settingsDto != null ? new EconomicAssumptionsModel(settingsDto.getInflationRate()) : null,
                mapList(dto.getPlacements(), this::toPlacementModel),
                mapList(dto.getRealEstate(), this::toRealEstateModel),
                PatrimoineTransferConverter.toWealth(transfers),
                mapList(dto.getAssetCategories(), this::toAssetCategoryModel),
                mapList(dto.getLoans(), this::toLoanModel),
                mapList(dto.getObjectifs(), this::toObjectifModel),
                toBankImportModel(dto.getBankImport()),
                toObjectifsParameters(dto));
    }

    private static <D, M> List<M> mapList(List<D> dtos, java.util.function.Function<D, M> mapper) {
        return dtos != null ? dtos.stream().map(mapper).collect(Collectors.toList()) : List.of();
    }

    /**
     * Vue composite exposée par l'API (RES-010) : le budget est lu depuis la vue de façade
     * dédiée, et non depuis le snapshot global.
     */
    public BudgetDataDto toBudgetDataDto(BudgetFacadeView view) {
        if (view == null) {
            return null;
        }
        BudgetDataDto dto = new BudgetDataDto();
        dto.setBankImport(toBankImportDto(view.bankImport()));
        dto.setCharges(
                view.charges() != null ? view.charges().stream().map(this::toChargeDto).collect(Collectors.toList())
                        : List.of());
        dto.setIncomes(
                view.incomes() != null ? view.incomes().stream().map(this::toIncomeDto).collect(Collectors.toList())
                        : List.of());
        dto.setPlacements(view.placements() != null
                ? view.placements().stream().map(this::toPlacementDto).collect(Collectors.toList())
                : List.of());
        dto.setRealEstate(view.realEstate() != null
                ? view.realEstate().stream().map(this::toRealEstateDto).collect(Collectors.toList())
                : List.of());
        dto.setLoans(view.loans() != null
                ? view.loans().stream().map(this::toLoanDto).collect(Collectors.toList())
                : List.of());
        dto.setRetirement(toRetirementDto(view.retirement()));
        dto.setSettings(toSettingsDto(view.settings(), view.objectifsParameters(), view.retirement()));
        dto.setTaxChildren(view.taxChildren() != null
                ? view.taxChildren().stream().map(this::toTaxChildDto).collect(Collectors.toList())
                : List.of());
        dto.setTaxBrackets(view.taxBrackets() != null
                ? view.taxBrackets().stream().map(this::toTaxBracketDto).collect(Collectors.toList())
                : List.of());
        dto.setTaxRateOverrides(view.taxRateOverrides() != null
                ? view.taxRateOverrides().stream().map(this::toTaxRateOverrideDto).collect(Collectors.toList())
                : List.of());
        dto.setTaxActualOverrides(view.taxActualOverrides() != null
                ? view.taxActualOverrides().stream().map(this::toTaxActualOverrideDto).collect(Collectors.toList())
                : List.of());
        dto.setOneoff(view.oneoff() != null
                ? view.oneoff().stream().map(this::toOneOffExpenseDto).collect(Collectors.toList())
                : List.of());
        dto.setTransfers(view.transfers() != null
                ? view.transfers().stream().map(this::toTransferDto).collect(Collectors.toList())
                : List.of());
        dto.setVariableIncomes(view.variableIncomes() != null
                ? view.variableIncomes().stream().map(this::toVariableIncomeDto).collect(Collectors.toList())
                : List.of());
        dto.setVariableOverrides(view.variableOverrides() != null
                ? view.variableOverrides().stream().map(this::toVariableOverrideDto).collect(Collectors.toList())
                : List.of());
        dto.setAssetCategories(view.assetCategories() != null
                ? view.assetCategories().stream().map(this::toAssetCategoryDto).collect(Collectors.toList())
                : List.of());
        dto.setObjectifs(view.objectifs() != null
                ? view.objectifs().stream().map(this::toObjectifDto).collect(Collectors.toList())
                : List.of());
        return dto;
    }

    public OverviewResponseDto toDto(OverviewResultModel model) {
        return toDto(model, null);
    }

    public OverviewResponseDto toDto(OverviewResultModel model, BudgetFacadeView data) {
        if (model == null) {
            return null;
        }

        BudgetDataDto dataDto = data != null ? toBudgetDataDto(data) : null;
        List<CashflowYearDto> cashflowDtos = model.cashflow() != null
                ? model.cashflow().stream().map(this::toCashflowYearDto).collect(Collectors.toList())
                : List.of();
        PatrimoineProjectionsDto patrimoineDto = toPatrimoineProjectionsDto(model.patrimoine());
        TripleAmountDto retirePatrimoineDto = toTripleAmountDto(model.retirePatrimoine());
        TripleAmountDto fireRenteDto = toTripleAmountDto(model.fireRente());
        TripleAmountDto financialOnlyRenteDto = toTripleAmountDto(model.financialOnlyRente());

        OverviewResponseDto dto = new OverviewResponseDto();
        dto.setData(dataDto);
        dto.setYears(model.years());
        dto.setCashflow(cashflowDtos);
        dto.setPatrimoine(patrimoineDto);
        dto.setUseConstantEuros(model.useConstantEuros());
        dto.setRetireYear(model.retireYear());
        dto.setPivotBalance(model.pivotBalance());
        dto.setPivotDate(model.pivotDate());
        dto.setPatrimoineActuel(model.patrimoineActuel());
        dto.setFluxNetActuel(model.fluxNetActuel());
        dto.setRetireCharges(model.retireCharges());
        dto.setTotalPensions(model.totalPensions());
        dto.setRetirePatrimoine(retirePatrimoineDto);
        dto.setFireRente(fireRenteDto);
        dto.setFinancialOnlyRente(financialOnlyRenteDto);

        return dto;
    }

    public CashflowYearDto toCashflowYearDto(OverviewCashflowYearModel m) {
        if (m == null)
            return null;
        CashflowYearDto dto = new CashflowYearDto();
        dto.setYear(m.year());
        dto.setIncome(m.income());
        dto.setVariableIncome(m.variableIncome());
        dto.setSavings(m.savings());
        dto.setCharges(m.charges());
        dto.setOneoff(m.oneoff());
        dto.setTransfersY(m.transfersY());
        dto.setImpots(m.impots());
        dto.setRegularisation(m.regularisation());
        dto.setNet(m.net());
        dto.setBalance(m.balance());
        return dto;
    }

    public PatrimoineProjectionsDto toPatrimoineProjectionsDto(OverviewPatrimoineProjectionsModel m) {
        if (m == null)
            return null;
        List<PatrimoinePerPlacementDto> perPlacement = m.perPlacement() != null
                ? m.perPlacement().stream().map(this::toPatrimoinePerPlacementDto).collect(Collectors.toList())
                : List.of();
        List<PatrimoineYearDto> totals = m.totals() != null
                ? m.totals().stream().map(this::toPatrimoineYearDto).collect(Collectors.toList())
                : List.of();
        PatrimoineProjectionsDto dto = new PatrimoineProjectionsDto();
        dto.setPerPlacement(perPlacement);
        dto.setTotals(totals);
        return dto;
    }

    public PatrimoinePerPlacementDto toPatrimoinePerPlacementDto(OverviewPatrimoinePerPlacementModel m) {
        if (m == null)
            return null;
        List<PatrimoineYearDto> rows = m.rows() != null
                ? m.rows().stream().map(this::toPatrimoineYearDto).collect(Collectors.toList())
                : List.of();
        PatrimoinePerPlacementDto dto = new PatrimoinePerPlacementDto();
        dto.setLabel(m.label());
        dto.setRows(rows);
        return dto;
    }

    public PatrimoineYearDto toPatrimoineYearDto(OverviewPatrimoineYearModel m) {
        if (m == null)
            return null;

        PatrimoineYearDto dto = new PatrimoineYearDto();
        dto.setYear(m.year());
        dto.setPess(m.pess());
        dto.setCorr(m.corr());
        dto.setOpti(m.opti());
        return dto;
    }

    public TripleAmountDto toTripleAmountDto(OverviewTripleAmountModel m) {
        if (m == null)
            return null;
        TripleAmountDto dto = new TripleAmountDto();
        dto.setPess(m.pess());
        dto.setCorr(m.corr());
        dto.setOpti(m.opti());
        return dto;
    }

    public CashflowYearDto toCashflowYearDto(CashflowYearModel m) {
        if (m == null)
            return null;
        CashflowYearDto dto = new CashflowYearDto();
        dto.setYear(m.year());
        dto.setIncome(m.income());
        dto.setVariableIncome(m.variableIncome());
        dto.setSavings(m.savings());
        dto.setCharges(m.charges());
        dto.setOneoff(m.oneoff());
        dto.setTransfersY(m.transfersY());
        dto.setImpots(m.impots());
        dto.setRegularisation(m.regularisation());
        dto.setNet(m.net());
        dto.setBalance(m.balance());
        return dto;
    }

    public PatrimoineProjectionsDto toPatrimoineProjectionsDto(PatrimoineProjectionsModel m) {
        if (m == null)
            return null;
        List<PatrimoinePerPlacementDto> perPlacement = m.perPlacement() != null
                ? m.perPlacement().stream().map(this::toPatrimoinePerPlacementDto).collect(Collectors.toList())
                : List.of();
        List<PatrimoineYearDto> totals = m.totals() != null
                ? m.totals().stream().map(this::toPatrimoineYearDto).collect(Collectors.toList())
                : List.of();
        PatrimoineProjectionsDto dto = new PatrimoineProjectionsDto();
        dto.setPerPlacement(perPlacement);
        dto.setTotals(totals);
        return dto;
    }

    public PatrimoinePerPlacementDto toPatrimoinePerPlacementDto(PatrimoinePerPlacementModel m) {
        if (m == null)
            return null;
        List<PatrimoineYearDto> rows = m.rows() != null
                ? m.rows().stream().map(this::toPatrimoineYearDto).collect(Collectors.toList())
                : List.of();
        PatrimoinePerPlacementDto dto = new PatrimoinePerPlacementDto();
        dto.setLabel(m.label());
        dto.setRows(rows);
        return dto;
    }

    public PatrimoineYearDto toPatrimoineYearDto(PatrimoineYearModel m) {
        if (m == null)
            return null;

        PatrimoineYearDto dto = new PatrimoineYearDto();
        dto.setYear(m.year());
        dto.setPess(m.pess());
        dto.setCorr(m.corr());
        dto.setOpti(m.opti());
        return dto;
    }

    public TripleAmountDto toTripleAmountDto(TripleAmountModel m) {
        if (m == null)
            return null;
        TripleAmountDto dto = new TripleAmountDto();
        dto.setPess(m.pess());
        dto.setCorr(m.corr());
        dto.setOpti(m.opti());
        return dto;
    }

    /**
     * Extrait les paramètres du domaine Objectifs d'un {@link BudgetDataDto} (RF-700) : ils ne
     * font plus partie des paramètres généraux mais restent portés par {@code settings} dans le
     * contrat d'API.
     */
    public ObjectifsParameters toObjectifsParameters(BudgetDataDto dto) {
        if (dto == null || dto.getSettings() == null) {
            return ObjectifsParameters.defaults();
        }
        return new ObjectifsParameters(
                dto.getSettings().getGoalSecureHorizonMonths(),
                dto.getSettings().getGoalLiquidHorizonMonths());
    }

    private SettingsDto toSettingsDto(SettingsView model, ObjectifsParameters objectifs, RetirementModel retirement) {
        if (model == null)
            return null;
        SettingsDto dto = new SettingsDto();
        dto.setBirthYear(model.birthYear());
        dto.setRetireAge(model.retireAge());
        dto.setSimulateUntilAge(model.simulateUntilAge());
        dto.setInflationRate(model.inflationRate());
        dto.setPivotDate(model.pivotDate());
        dto.setPivotMode(model.pivotMode());
        dto.setStartBalance(model.startBalance());
        dto.setChildExitAge(model.childExitAge());
        dto.setTaxAbattement(model.taxAbattement());
        dto.setPass2026(retirement != null ? retirement.pass2026() : null);
        dto.setPassGrowthRate(retirement != null ? retirement.passGrowthRate() : null);
        dto.setSweepEnabled(model.sweepEnabled());
        dto.setCashCeiling(model.cashCeiling());
        dto.setCashFloor(model.cashFloor());
        dto.setCashAlertThreshold(model.cashAlertThreshold());
        ObjectifsParameters goals = objectifs != null ? objectifs : ObjectifsParameters.defaults();
        dto.setGoalSecureHorizonMonths(goals.secureHorizonMonths());
        dto.setGoalLiquidHorizonMonths(goals.liquidHorizonMonths());
        return dto;
    }

    private IncomeModel toIncomeModel(IncomeDto dto) {
        if (dto == null)
            return null;
        return new IncomeModel(dto.getId(), dto.getLabel(), dto.getMonthly(), dto.getStart(), dto.getEnd(),
                dto.getGrowthRate(), dto.getCategoryId(), dto.getNotes());
    }

    private IncomeDto toIncomeDto(IncomeModel m) {
        if (m == null)
            return null;
        IncomeDto dto = new IncomeDto();
        dto.setId(m.id());
        dto.setLabel(m.label());
        dto.setMonthly(m.monthly());
        dto.setStart(m.start());
        dto.setEnd(m.end());
        dto.setGrowthRate(m.growthRate());
        dto.setCategoryId(m.categoryId());
        dto.setNotes(m.notes());
        return dto;
    }

    private ChargeModel toChargeModel(ChargeDto dto) {
        if (dto == null)
            return null;
        return new ChargeModel(dto.getId(), dto.getLabel(), dto.getMonthly(), dto.getStart(), dto.getEnd(),
                dto.getGrowthRate(), dto.getCategoryId(), dto.getNotes(),
                dto.getDueMonths() != null ? new java.util.ArrayList<>(dto.getDueMonths()) : java.util.List.of(),
                Boolean.TRUE.equals(dto.getCertain()));
    }

    private ChargeDto toChargeDto(ChargeModel m) {
        if (m == null)
            return null;
        ChargeDto dto = new ChargeDto();
        dto.setId(m.id());
        dto.setLabel(m.label());
        dto.setMonthly(m.monthly());
        dto.setStart(m.start());
        dto.setEnd(m.end());
        dto.setGrowthRate(m.growthRate());
        dto.setCategoryId(m.categoryId());
        dto.setNotes(m.notes());
        dto.setDueMonths(m.dueMonths() != null ? new java.util.ArrayList<>(m.dueMonths()) : null);
        dto.setCertain(m.certain());
        return dto;
    }

    private PlacementModel toPlacementModel(PlacementDto dto) {
        if (dto == null)
            return null;
        List<PlacementHistoryEntryModel> history = dto.getHistory() != null
                ? dto.getHistory().stream().map(this::toPlacementHistoryEntryModel).collect(Collectors.toList())
                : List.of();
        return new PlacementModel(dto.getId(), dto.getLabel(), dto.getCategory(), dto.getBalance(),
                dto.getBalanceDate(), dto.getMonthly(), dto.getMonthlyFrom(), dto.getMonthlyUntil(), dto.getRatePess(),
                dto.getRateCorr(), dto.getRateOpti(), dto.getExcludedFromRetirement(), dto.getNotes(),
                dto.getSweepPriority(), dto.getSweepCap(), dto.getPauseTriggerBalance(), dto.getPausePriority(),
                dto.getCategoryId(), history);
    }

    private PlacementDto toPlacementDto(PlacementModel m) {
        if (m == null)
            return null;
        PlacementDto dto = new PlacementDto();
        dto.setId(m.id());
        dto.setLabel(m.label());
        dto.setCategory(m.category());
        dto.setBalance(m.balance());
        dto.setBalanceDate(m.balanceDate());
        dto.setMonthly(m.monthly());
        dto.setMonthlyFrom(m.monthlyFrom());
        dto.setMonthlyUntil(m.monthlyUntil());
        dto.setRatePess(m.ratePess());
        dto.setRateCorr(m.rateCorr());
        dto.setRateOpti(m.rateOpti());
        dto.setExcludedFromRetirement(m.excludedFromRetirement());
        dto.setNotes(m.notes());
        dto.setSweepPriority(m.sweepPriority());
        dto.setSweepCap(m.sweepCap());
        dto.setPauseTriggerBalance(m.pauseTriggerBalance());
        dto.setPausePriority(m.pausePriority());
        dto.setCategoryId(m.categoryId());
        dto.setHistory(m.getEffectiveHistory().stream().map(this::toPlacementHistoryEntryDto)
                .collect(Collectors.toList()));
        return dto;
    }

    private PlacementHistoryEntryDto toPlacementHistoryEntryDto(PlacementHistoryEntryModel m) {
        if (m == null)
            return null;
        PlacementHistoryEntryDto dto = new PlacementHistoryEntryDto();
        dto.setId(m.id());
        dto.setDate(m.date());
        dto.setValue(m.value());
        dto.setNotes(m.notes());
        return dto;
    }

    private PlacementHistoryEntryModel toPlacementHistoryEntryModel(PlacementHistoryEntryDto dto) {
        if (dto == null)
            return null;
        return new PlacementHistoryEntryModel(dto.getId(), dto.getDate(), dto.getValue(), dto.getNotes());
    }

    private RealEstateModel toRealEstateModel(RealEstateDto dto) {
        if (dto == null)
            return null;
        return new RealEstateModel(dto.getId(), dto.getLabel(), dto.getType(), dto.getCurrentValue(),
                dto.getValuationYear(), dto.getAnnualGrowthRate(), dto.getNotes());
    }

    private RealEstateDto toRealEstateDto(RealEstateModel m) {
        if (m == null)
            return null;
        RealEstateDto dto = new RealEstateDto();
        dto.setId(m.id());
        dto.setLabel(m.label());
        dto.setType(m.type());
        dto.setCurrentValue(m.currentValue());
        dto.setValuationYear(m.valuationYear());
        dto.setAnnualGrowthRate(m.annualGrowthRate());
        dto.setNotes(m.notes());
        return dto;
    }

    private RetirementModel toRetirementModel(RetirementDto dto) {
        if (dto == null)
            return null;
        List<RetirementModel.RetirementPersonModel> people = dto.getPeople() != null
                ? dto.getPeople().stream().map(this::toRetirementPersonModel).collect(Collectors.toList())
                : List.of();
        return new RetirementModel(people, dto.getPass2026(), dto.getPassGrowthRate(), dto.getAgircPointValue(),
                dto.getAgircPointDateGlobal(), dto.getAgircPointGrowthRate());
    }

    /**
     * SET-040 : compatibilité des imports JSON antérieurs, où {@code pass2026} / {@code passGrowthRate}
     * pouvaient n'être renseignés que dans {@code settings}. La retraite reste prioritaire ; la valeur
     * historique de {@code settings} ne sert que si la retraite n'en porte pas.
     */
    private RetirementModel withLegacyPassFallback(RetirementModel retirement, SettingsDto legacySettings) {
        if (retirement == null || legacySettings == null) {
            return retirement;
        }
        BigDecimal pass2026 = retirement.pass2026() != null ? retirement.pass2026() : legacySettings.getPass2026();
        BigDecimal passGrowthRate = retirement.passGrowthRate() != null
                ? retirement.passGrowthRate()
                : legacySettings.getPassGrowthRate();
        if (pass2026 == retirement.pass2026() && passGrowthRate == retirement.passGrowthRate()) {
            return retirement;
        }
        return new RetirementModel(retirement.people(), pass2026, passGrowthRate, retirement.agircPointValue(),
                retirement.agircPointDateGlobal(), retirement.agircPointGrowthRate());
    }

    private RetirementDto toRetirementDto(RetirementModel m) {
        if (m == null)
            return null;
        List<RetirementPersonDto> people = m.people() != null
                ? m.people().stream().map(this::toRetirementPersonDto).collect(Collectors.toList())
                : List.of();
        RetirementDto dto = new RetirementDto();
        dto.setPeople(people);
        dto.setPass2026(m.pass2026());
        dto.setPassGrowthRate(m.passGrowthRate());
        dto.setAgircPointValue(m.agircPointValue());
        dto.setAgircPointDateGlobal(m.agircPointDateGlobal());
        dto.setAgircPointGrowthRate(m.agircPointGrowthRate());
        return dto;
    }

    private RetirementModel.RetirementPersonModel toRetirementPersonModel(RetirementPersonDto dto) {
        if (dto == null)
            return null;
        List<RetirementModel.SalaryHistoryModel> sal = dto.getSalaryHistory() != null ? dto.getSalaryHistory().stream()
                .map(s -> new RetirementModel.SalaryHistoryModel(s.getYear(), s.getSalary()))
                .collect(Collectors.toList()) : List.of();
        return new RetirementModel.RetirementPersonModel(dto.getId(), dto.getName(), dto.getBirthYear(),
                dto.getIncomeLabel(), dto.getTrimestresValides(), dto.getTrimestresDate(), sal, dto.getAgircPoints(),
                dto.getRatioPointsParEuro(), dto.getCadre());
    }

    private RetirementPersonDto toRetirementPersonDto(RetirementModel.RetirementPersonModel m) {
        if (m == null)
            return null;
        List<SalaryHistoryDto> sal = List.of();
        if (m.salaryHistory() != null) {
            sal = new ArrayList<>();
            for (RetirementModel.SalaryHistoryModel s : m.salaryHistory()) {
                SalaryHistoryDto dto = new SalaryHistoryDto();
                dto.setYear(s.year());
                dto.setSalary(s.salary());
                sal.add(dto);
            }
        }
        RetirementPersonDto dto = new RetirementPersonDto();
        dto.setId(m.id());
        dto.setName(m.name());
        dto.setBirthYear(m.birthYear());
        dto.setIncomeLabel(m.incomeLabel());
        dto.setTrimestresValides(m.trimestresValides());
        dto.setTrimestresDate(m.trimestresDate());
        dto.setSalaryHistory(sal);
        dto.setAgircPoints(m.agircPoints());
        dto.setRatioPointsParEuro(m.ratioPointsParEuro());
        dto.setCadre(m.cadre());
        return dto;
    }

    private TaxChildModel toTaxChildModel(TaxChildDto dto) {
        if (dto == null)
            return null;
        return new TaxChildModel(dto.getId(), dto.getName(), dto.getBirthYear());
    }

    private TaxChildDto toTaxChildDto(TaxChildModel m) {
        if (m == null)
            return null;
        TaxChildDto dto = new TaxChildDto();
        dto.setId(m.id());
        dto.setName(m.name());
        dto.setBirthYear(m.birthYear());
        return dto;
    }

    private TaxBracketModel toTaxBracketModel(TaxBracketDto dto) {
        if (dto == null)
            return null;
        return new TaxBracketModel(dto.getId(), dto.getUpTo(), dto.getRate());
    }

    private TaxBracketDto toTaxBracketDto(TaxBracketModel m) {
        if (m == null)
            return null;
        TaxBracketDto dto = new TaxBracketDto();
        dto.setId(m.id());
        dto.setUpTo(m.upTo());
        dto.setRate(m.rate());
        return dto;
    }

    private TaxRateOverrideModel toTaxRateOverrideModel(TaxRateOverrideDto dto) {
        if (dto == null)
            return null;
        return new TaxRateOverrideModel(dto.getYear(), dto.getRate());
    }

    private TaxRateOverrideDto toTaxRateOverrideDto(TaxRateOverrideModel m) {
        if (m == null)
            return null;
        TaxRateOverrideDto dto = new TaxRateOverrideDto();
        dto.setYear(m.year());
        dto.setRate(m.rate());
        return dto;
    }

    private TaxActualOverrideModel toTaxActualOverrideModel(TaxActualOverrideDto dto) {
        if (dto == null)
            return null;
        return new TaxActualOverrideModel(dto.getYear(), dto.getAmount());
    }

    private TaxActualOverrideDto toTaxActualOverrideDto(TaxActualOverrideModel m) {
        if (m == null)
            return null;
        TaxActualOverrideDto dto = new TaxActualOverrideDto();
        dto.setYear(m.year());
        dto.setAmount(m.amount());
        return dto;
    }

    private OneOffExpenseModel toOneOffExpenseModel(OneOffExpenseDto dto) {
        if (dto == null)
            return null;
        return new OneOffExpenseModel(dto.getId(), dto.getLabel(), dto.getDate(), dto.getAmount(), dto.getNotes());
    }

    private OneOffExpenseDto toOneOffExpenseDto(OneOffExpenseModel m) {
        if (m == null)
            return null;
        OneOffExpenseDto dto = new OneOffExpenseDto();
        dto.setId(m.id());
        dto.setLabel(m.label());
        dto.setDate(m.date());
        dto.setAmount(m.amount());
        dto.setNotes(m.notes());
        return dto;
    }

    private TransferModel toTransferModel(TransferDto dto) {
        if (dto == null)
            return null;
        return new TransferModel(dto.getId(), dto.getPlacement(), dto.getDate(), dto.getAmount(), dto.getNotes());
    }

    private TransferDto toTransferDto(TransferModel m) {
        if (m == null)
            return null;
        TransferDto dto = new TransferDto();
        dto.setId(m.id());
        dto.setPlacement(m.placement());
        dto.setDate(m.date());
        dto.setAmount(m.amount());
        dto.setNotes(m.notes());
        return dto;
    }

    private ObjectifModel toObjectifModel(ObjectifDto dto) {
        if (dto == null)
            return null;
        List<ObjectifAllocationModel> allocations = dto.getAllocations() != null
                ? dto.getAllocations().stream().map(this::toObjectifAllocationModel).collect(Collectors.toList())
                : List.of();
        return new ObjectifModel(dto.getId(), dto.getLabel(), dto.getTargetAmount(), dto.getAllocatedAmount(),
                dto.getTargetDate(), dto.getSourcePlacementId(), dto.getNotes(), allocations);
    }

    private ObjectifDto toObjectifDto(ObjectifModel m) {
        if (m == null)
            return null;
        ObjectifDto dto = new ObjectifDto();
        dto.setId(m.id());
        dto.setLabel(m.label());
        dto.setTargetAmount(m.targetAmount());
        dto.setAllocatedAmount(m.allocatedAmount());
        dto.setTargetDate(m.targetDate());
        dto.setSourcePlacementId(m.sourcePlacementId());
        dto.setNotes(m.notes());
        dto.setAllocations(m.getEffectiveAllocations().stream().map(this::toObjectifAllocationDto)
                .collect(Collectors.toList()));
        return dto;
    }

    private ObjectifAllocationModel toObjectifAllocationModel(ObjectifAllocationDto dto) {
        if (dto == null)
            return null;
        return new ObjectifAllocationModel(dto.getId(), dto.getPlacementId(), dto.getAmount());
    }

    private ObjectifAllocationDto toObjectifAllocationDto(ObjectifAllocationModel m) {
        if (m == null)
            return null;
        ObjectifAllocationDto dto = new ObjectifAllocationDto();
        dto.setId(m.id());
        dto.setPlacementId(m.placementId());
        dto.setAmount(m.amount());
        return dto;
    }

    private VariableIncomeModel toVariableIncomeModel(VariableIncomeDto dto) {
        if (dto == null)
            return null;
        return new VariableIncomeModel(dto.getId(), dto.getLabel(), dto.getRefIncomeLabel(), dto.getRate(),
                dto.getStartYear(), dto.getEndYear(), dto.getTaxable());
    }

    private VariableIncomeDto toVariableIncomeDto(VariableIncomeModel m) {
        if (m == null)
            return null;
        VariableIncomeDto dto = new VariableIncomeDto();
        dto.setId(m.id());
        dto.setLabel(m.label());
        dto.setRefIncomeLabel(m.refIncomeLabel());
        dto.setRate(m.rate());
        dto.setStartYear(m.startYear());
        dto.setEndYear(m.endYear());
        dto.setTaxable(m.taxable());
        return dto;
    }

    private VariableOverrideModel toVariableOverrideModel(VariableOverrideDto dto) {
        if (dto == null)
            return null;
        return new VariableOverrideModel(dto.getId(), dto.getLabel(), dto.getYear(), dto.getAmount(), dto.getTaxable());
    }

    private VariableOverrideDto toVariableOverrideDto(VariableOverrideModel m) {
        if (m == null)
            return null;
        VariableOverrideDto dto = new VariableOverrideDto();
        dto.setId(m.id());
        dto.setLabel(m.label());
        dto.setYear(m.year());
        dto.setAmount(m.amount());
        dto.setTaxable(m.taxable());
        return dto;
    }

    private BankImportModel toBankImportModel(BankImportDto dto) {
        if (dto == null)
            return null;
        List<BankImportModel.BankTransactionModel> txs = dto.getTransactions() != null ? dto.getTransactions().stream()
                .map(t -> new BankImportModel.BankTransactionModel(
                        t.getId(),
                        t.getDate(),
                        t.getLabel(),
                        t.getType(),
                        t.getAmount(),
                        t.getCategoryId(),
                        t.getSplits() != null ? t.getSplits().stream().map(s -> new BankImportModel.BankTransactionSplitModel(s.getId(), s.getCategoryId(), s.getAmount(), s.getLabel())).collect(Collectors.toList()) : List.of(),
                        // CPT-09 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4) :
                        // absence du champ dans un export antérieur à CPT-09 traitée comme "" (normalisation déjà
                        // assurée par le constructeur canonique de BankTransactionModel).
                        t.getComment()
                ))
                .collect(Collectors.toList()) : List.of();
        List<BankImportModel.CategoryModel> categories = dto.getCategories() != null ? dto.getCategories().stream()
                .map(c -> new BankImportModel.CategoryModel(c.getId(), c.getLabel(),
                        c.getKind() != null ? c.getKind().getValue() : null,
                        c.getCompressible() != null ? c.getCompressible().getValue() : null))
                .collect(Collectors.toList()) : List.of();
        List<BankImportModel.MatchingModel> matchings = dto.getMatchings() != null ? dto.getMatchings().stream()
                .map(mm -> new BankImportModel.MatchingModel(mm.getMonth(),
                        mm.getLinks() != null ? mm.getLinks().stream()
                                .map(l -> new BankImportModel.MatchingLinkModel(l.getBudgetLineId(), l.getTxIds()))
                                .collect(Collectors.toList()) : List.of()))
                .collect(Collectors.toList()) : List.of();
        List<BankImportModel.PendingOperationModel> pendingOperations = dto.getPendingOperations() != null ? dto.getPendingOperations().stream()
                .map(p -> new BankImportModel.PendingOperationModel(
                        p.getId(), p.getDate(), p.getExpectedDate(),
                        p.getType(), p.getRefNumber(), p.getLabel(), p.getAmount(), p.getCategoryId(),
                        p.getStatus(), p.getLinkedTxId(), p.getClearedDate(), p.getNotes(),
                        p.getSplits() != null ? p.getSplits().stream().map(s -> new BankImportModel.BankTransactionSplitModel(s.getId(), s.getCategoryId(), s.getAmount(), s.getLabel())).collect(Collectors.toList()) : List.of(),
                        p.getBudgetLineId(),
                        // PROV-16 : absence du champ dans un export anterieur a PROV-15 traitee comme "manual"
                        // (normalisation deja assuree par le constructeur canonique de PendingOperationModel).
                        p.getOrigin()
                ))
                .collect(Collectors.toList()) : List.of();
        List<BankImportModel.BankImportRuleModel> rules = dto.getRules() != null ? dto.getRules().stream()
                .map(r -> new BankImportModel.BankImportRuleModel(r.getId(), r.getMatchText(), r.getCategoryId()))
                .collect(Collectors.toList()) : List.of();
        BankColumnMappingDto cm = dto.getColumnMapping();
        BankImportModel.BankColumnMappingModel columnMapping = cm != null
                ? new BankImportModel.BankColumnMappingModel(cm.getDelimiter(), cm.getDateFormat(), cm.getHasHeader(),
                        cm.getDateCol(), cm.getLabelCol(), cm.getTypeCol(), cm.getAmountCol())
                : null;
        return new BankImportModel(columnMapping, categories, rules, txs, pendingOperations, matchings);
    }

    private BankImportDto toBankImportDto(BankImportModel m) {
        if (m == null)
            return null;
        List<BankTransactionDto> txs = m.transactions() != null ? m.transactions().stream().map(t -> {
            BankTransactionDto dto = new BankTransactionDto();
            dto.setId(t.id());
            dto.setDate(t.date());
            dto.setLabel(t.label());
            dto.setType(t.type());
            dto.setAmount(t.amount());
            dto.setCategoryId(t.categoryId());
            // CPT-09 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4)
            dto.setComment(t.comment());
            if (t.splits() != null && !t.splits().isEmpty()) {
                dto.setSplits(t.splits().stream().map(s -> {
                    BankTransactionSplitDto sdto = new BankTransactionSplitDto();
                    sdto.setId(s.id());
                    sdto.setCategoryId(s.categoryId());
                    sdto.setAmount(s.amount());
                    sdto.setLabel(s.label());
                    return sdto;
                }).collect(Collectors.toList()));
            } else {
                dto.setSplits(List.of());
            }
            return dto;
        }).collect(Collectors.toList()) : List.of();
        List<BankImportCategoryDto> categories = m.categories() != null ? m.categories().stream().map(c -> {
            BankImportCategoryDto dto = new BankImportCategoryDto();
            dto.setId(c.id());
            dto.setLabel(c.label());
            dto.setKind(c.kind() != null ? BankImportCategoryDto.KindEnum.fromValue(c.kind()) : null);
            dto.setCompressible(c.compressible() != null ? BankImportCategoryDto.CompressibleEnum.fromValue(c.compressible()) : null);
            return dto;
        }).collect(Collectors.toList()) : List.of();
        List<BankImportMatchingDto> matchings = m.matchings() != null ? m.matchings().stream().map(mm -> {
            BankImportMatchingDto dto = new BankImportMatchingDto();
            dto.setMonth(mm.month());
            dto.setLinks(mm.links() != null ? mm.links().stream().map(l -> {
                BankImportMatchingLinkDto ldto = new BankImportMatchingLinkDto();
                ldto.setBudgetLineId(l.budgetLineId());
                ldto.setTxIds(l.txIds());
                return ldto;
            }).collect(Collectors.toList()) : List.of());
            return dto;
        }).collect(Collectors.toList()) : List.of();
        List<PendingOperationDto> pendingOperations = m.pendingOperations() != null ? m.pendingOperations().stream().map(p -> {
            PendingOperationDto dto = new PendingOperationDto();
            dto.setId(p.id());
            dto.setDate(p.date());
            dto.setExpectedDate(p.expectedDate());
            dto.setType(p.type());
            dto.setRefNumber(p.refNumber());
            dto.setLabel(p.label());
            dto.setAmount(p.amount());
            dto.setCategoryId(p.categoryId());
            dto.setStatus(p.status());
            dto.setLinkedTxId(p.linkedTxId());
            dto.setClearedDate(p.clearedDate());
            dto.setNotes(p.notes());
            dto.setBudgetLineId(p.budgetLineId());
            dto.setOrigin(p.origin());
            if (p.splits() != null && !p.splits().isEmpty()) {
                dto.setSplits(p.splits().stream().map(s -> {
                    BankTransactionSplitDto sdto = new BankTransactionSplitDto();
                    sdto.setId(s.id());
                    sdto.setCategoryId(s.categoryId());
                    sdto.setAmount(s.amount());
                    sdto.setLabel(s.label());
                    return sdto;
                }).collect(Collectors.toList()));
            } else {
                dto.setSplits(List.of());
            }
            return dto;
        }).collect(Collectors.toList()) : List.of();
        List<BankImportRuleDto> rules = m.rules() != null ? m.rules().stream().map(r -> {
            BankImportRuleDto dto = new BankImportRuleDto();
            dto.setId(r.id());
            dto.setMatchText(r.matchText());
            dto.setCategoryId(r.categoryId());
            return dto;
        }).collect(Collectors.toList()) : List.of();
        BankColumnMappingDto columnMapping = null;
        if (m.columnMapping() != null) {
            columnMapping = new BankColumnMappingDto();
            columnMapping.setDelimiter(m.columnMapping().delimiter());
            columnMapping.setDateFormat(m.columnMapping().dateFormat());
            columnMapping.setHasHeader(m.columnMapping().hasHeader());
            columnMapping.setDateCol(m.columnMapping().dateCol());
            columnMapping.setLabelCol(m.columnMapping().labelCol());
            columnMapping.setTypeCol(m.columnMapping().typeCol());
            columnMapping.setAmountCol(m.columnMapping().amountCol());
        }
        BankImportDto dto = new BankImportDto();
        dto.setTransactions(txs);
        dto.setCategories(categories);
        dto.setMatchings(matchings);
        dto.setPendingOperations(pendingOperations);
        dto.setRules(rules);
        dto.setColumnMapping(columnMapping);
        return dto;
    }
    
    private LoanModel toLoanModel(LoanDto dto) {
        if (dto == null) {
            return null;
        }
        return new LoanModel(dto.getId(), dto.getLabel(), dto.getCrd(), dto.getRate(), dto.getMonthly(),
                dto.getInsurance(), dto.getStartDate(), dto.getEndDate(),
                dto.getInitialAmount(), dto.getTotalInstallments(), dto.getStepDate());
    }

    private LoanDto toLoanDto(LoanModel model) {
        if (model == null) {
            return null;
        }
        LoanDto dto = new LoanDto();
        dto.setId(model.id());
        dto.setLabel(model.label());
        dto.setCrd(model.crd());
        dto.setRate(model.rate());
        dto.setMonthly(model.monthly());
        dto.setInsurance(model.insurance());
        dto.setStartDate(model.startDate());
        dto.setEndDate(model.endDate());
        dto.setInitialAmount(model.initialAmount());
        dto.setTotalInstallments(model.totalInstallments());
        dto.setStepDate(model.stepDate());
        return dto;
    }

    private AssetCategoryModel toAssetCategoryModel(AssetCategoryDto dto) {
        if (dto == null) {
            return null;
        }
        return new AssetCategoryModel(dto.getId(), dto.getIcon(), dto.getName(), dto.getBucket());
    }

    private AssetCategoryDto toAssetCategoryDto(AssetCategoryModel model) {
        if (model == null) {
            return null;
        }
        AssetCategoryDto dto = new AssetCategoryDto();
        dto.setId(model.id());
        dto.setIcon(model.icon());
        dto.setName(model.name());
        dto.setBucket(model.bucket());
        return dto;
    }

    /**
     * CPT-21A (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.8) :
     * public, à la différence des autres conversions de ce mapper, car appelée depuis
     * {@code GlobalBudgetSnapshotService} (export du budget complet) plutôt que depuis une méthode
     * {@code toXxxDto} de cette classe — {@link Account} n'appartient pas au modèle
     * {@link BankImportModel} (voir CPT-04B), donc aucune méthode existante de ce mapper ne le
     * traverse.
     */
    public AccountDto toAccountDto(Account model) {
        if (model == null) {
            return null;
        }
        AccountDto dto = new AccountDto();
        dto.setId(model.id());
        dto.setLabel(model.label());
        dto.setStatus(model.status() != null ? AccountDto.StatusEnum.fromValue(model.status()) : null);
        dto.setInitialBalance(model.initialBalance());
        dto.setPivotDate(model.pivotDate());
        dto.setPivotMode(model.pivotMode() != null ? AccountDto.PivotModeEnum.fromValue(model.pivotMode()) : null);
        dto.setBalanceAtPivotDate(model.balanceAtPivotDate());
        return dto;
    }
}
