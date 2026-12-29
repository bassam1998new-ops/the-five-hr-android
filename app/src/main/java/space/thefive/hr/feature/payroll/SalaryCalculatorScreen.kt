package space.thefive.hr.feature.payroll

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveHrTopBar
import space.thefive.hr.ui.components.FiveProtoField
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Pure Egypt 2026 payroll breakdown matching Prototype v13 (`pay.js` `payOf` / Law 7/2024 + NOSI).
 */
data class EgyptSalaryBreakdown(
    val grossMonthly: Double,
    val insurableSalary: Double,
    val employeeSocialInsurance: Double,
    val employerSocialInsurance: Double,
    val annualTaxableIncome: Double,
    val monthlyIncomeTax: Double,
    val netMonthly: Double,
    val totalCompanyCost: Double,
)

object Egypt2026SalaryEngine {
    const val NOSI_CAP_MONTHLY = 16_700.0
    const val NOSI_EMPLOYEE_RATE = 0.11
    const val NOSI_EMPLOYER_RATE = 0.1875
    const val ANNUAL_PERSONAL_EXEMPTION = 20_000.0

    fun computeAnnualIncomeTax(annualTaxable: Double): Double {
        if (annualTaxable <= 0.0) return 0.0
        var remaining = annualTaxable
        var tax = 0.0
        val brackets = listOf(
            40_000.0 to 0.00,
            15_000.0 to 0.10, // 40k..55k
            15_000.0 to 0.15, // 55k..70k
            130_000.0 to 0.20, // 70k..200k
            200_000.0 to 0.225, // 200k..400k
            800_000.0 to 0.25, // 400k..1.2M
        )
        for ((band, rate) in brackets) {
            if (remaining <= 0.0) break
            val slice = min(remaining, band)
            tax += slice * rate
            remaining -= slice
        }
        if (remaining > 0.0) {
            tax += remaining * 0.275
        }
        return tax
    }

    fun calculateFromGross(grossMonthly: Double): EgyptSalaryBreakdown {
        val gross = grossMonthly.coerceAtLeast(0.0)
        val insurable = min(gross, NOSI_CAP_MONTHLY)
        val empNosi = insurable * NOSI_EMPLOYEE_RATE
        val coNosi = insurable * NOSI_EMPLOYER_RATE
        val annualTaxable = ((gross - empNosi) * 12.0 - ANNUAL_PERSONAL_EXEMPTION).coerceAtLeast(0.0)
        val monthlyTax = computeAnnualIncomeTax(annualTaxable) / 12.0
        val net = (gross - empNosi - monthlyTax).coerceAtLeast(0.0)
        return EgyptSalaryBreakdown(
            grossMonthly = gross,
            insurableSalary = insurable,
            employeeSocialInsurance = empNosi,
            employerSocialInsurance = coNosi,
            annualTaxableIncome = annualTaxable,
            monthlyIncomeTax = monthlyTax,
            netMonthly = net,
            totalCompanyCost = gross + coNosi,
        )
    }

    fun calculateFromTargetNet(targetNetMonthly: Double): EgyptSalaryBreakdown {
        val target = targetNetMonthly.coerceAtLeast(0.0)
        if (target <= 0.0) return calculateFromGross(0.0)
        var lo = target
        var hi = target * 2.2 + 5_000.0
        repeat(40) {
            val mid = (lo + hi) / 2.0
            val res = calculateFromGross(mid)
            if (res.netMonthly < target) {
                lo = mid
            } else {
                hi = mid
            }
        }
        return calculateFromGross((lo + hi) / 2.0)
    }
}

/**
 * Prototype v13 100% client-side Egypt 2026 Salary Calculator (`pay.js` `calc`).
 * Supports both Gross-to-Net and Net-to-Gross modes with full NOSI & Income Tax breakdown.
 */
@Composable
fun SalaryCalculatorScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var reverseNetToGross by remember { mutableStateOf(false) }
    var amountInput by remember { mutableStateOf("15000") }

    val parsedAmount = amountInput.filter { it.isDigit() || it == '.' }.toDoubleOrNull() ?: 0.0
    val breakdown = remember(parsedAmount, reverseNetToGross) {
        if (reverseNetToGross) {
            Egypt2026SalaryEngine.calculateFromTargetNet(parsedAmount)
        } else {
            Egypt2026SalaryEngine.calculateFromGross(parsedAmount)
        }
    }

    fun fmtEgp(value: Double): String {
        val nf = NumberFormat.getIntegerInstance(Locale.US)
        return "EGP ${nf.format(value.roundToLong())}"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("salary_calc_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space3),
            verticalArrangement = Arrangement.spacedBy(spacing.CardGapPhone),
        ) {
            FiveHrTopBar(
                title = stringResource(R.string.v13_calc_title),
                onBack = onBack,
            )

            Text(
                text = stringResource(R.string.v13_calc_subtitle),
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
            )

            // Gross -> Net | Net -> Gross switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_mode_switcher"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    false to Pair(R.string.v13_calc_mode_gross, "calc_mode_gross"),
                    true to Pair(R.string.v13_calc_mode_net, "calc_mode_net"),
                ).forEach { (isNetMode, meta) ->
                    val on = reverseNetToGross == isNetMode
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Tab) { reverseNetToGross = isNetMode }
                            .testTag(meta.second),
                        shape = RoundedCornerShape(12.dp),
                        color = if (on) FiveHrPalette.Brand else FiveHrPalette.Surface,
                        border = BorderStroke(1.dp, if (on) FiveHrPalette.Brand else FiveHrPalette.Line),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                            Text(
                                text = stringResource(meta.first),
                                style = textStyles.smallBold,
                                color = if (on) FiveHrPalette.Surface else FiveHrPalette.Ink,
                            )
                        }
                    }
                }
            }

            FiveProtoField(
                value = amountInput,
                onValueChange = { raw -> amountInput = raw.filter { it.isDigit() }.take(8) },
                label = stringResource(
                    if (reverseNetToGross) R.string.v13_calc_input_net else R.string.v13_calc_input_gross,
                ),
                keyboardType = KeyboardType.Number,
                inputTestTag = "calc_amount_input",
            )

            // Prototype v13 Blue Hero Result Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_hero_result"),
                shape = RoundedCornerShape(24.dp),
                color = FiveHrPalette.Brand,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (reverseNetToGross) R.string.v13_calc_gross_needed else R.string.v13_calc_person_gets,
                        ),
                        style = textStyles.smallBold,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    Text(
                        text = fmtEgp(if (reverseNetToGross) breakdown.grossMonthly else breakdown.netMonthly),
                        style = textStyles.screenTitle.copy(
                            fontWeight = FontWeight.Bold,
                            textDirection = TextDirection.Ltr,
                        ),
                        color = Color.White,
                        modifier = Modifier.testTag("calc_hero_value"),
                    )
                    Text(
                        text = stringResource(
                            R.string.v13_calc_company_pays,
                            fmtEgp(breakdown.totalCompanyCost),
                        ),
                        style = textStyles.small,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
            }

            // Breakdown card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_breakdown_card"),
                shape = RoundedCornerShape(18.dp),
                color = FiveHrPalette.Surface,
                border = BorderStroke(1.dp, FiveHrPalette.Line),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CalcRow(stringResource(R.string.v13_calc_row_gross), fmtEgp(breakdown.grossMonthly))
                    CalcRow(
                        stringResource(R.string.v13_calc_row_emp_nosi),
                        "-${fmtEgp(breakdown.employeeSocialInsurance)}",
                        valueColor = FiveHrPalette.Failed,
                    )
                    CalcRow(
                        stringResource(R.string.v13_calc_row_tax),
                        "-${fmtEgp(breakdown.monthlyIncomeTax)}",
                        valueColor = FiveHrPalette.Failed,
                    )
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    CalcRow(
                        stringResource(R.string.v13_calc_row_net),
                        fmtEgp(breakdown.netMonthly),
                        emphasized = true,
                        valueColor = FiveHrPalette.Brand,
                    )
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    CalcRow(
                        stringResource(R.string.v13_calc_row_co_nosi),
                        fmtEgp(breakdown.employerSocialInsurance),
                    )
                    CalcRow(
                        stringResource(R.string.v13_calc_row_total_cost),
                        fmtEgp(breakdown.totalCompanyCost),
                        emphasized = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun CalcRow(
    label: String,
    value: String,
    emphasized: Boolean = false,
    valueColor: Color = FiveHrPalette.Ink,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = if (emphasized) FiveHrTheme.textStyles.itemTitle else FiveHrTheme.textStyles.body,
            color = FiveHrPalette.Ink,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = (if (emphasized) FiveHrTheme.textStyles.itemTitle else FiveHrTheme.textStyles.body)
                .copy(textDirection = TextDirection.Ltr),
            color = valueColor,
        )
    }
}
