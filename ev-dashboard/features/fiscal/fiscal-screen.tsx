"use client";

import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Field, FieldLabel } from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import {
  Table,
  TableBody,
  TableCell,
  TableFooter,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { ExportButton } from "@/features/shared/csv-actions";
import { OptionSelect } from "@/features/shared/form-fields";
import { PageHeader } from "@/features/shared/page-header";
import { EmptyState, ErrorState, LoadingState } from "@/features/shared/states";
import { useApi, useRevision } from "@/hooks/use-api";
import { query } from "@/lib/api";
import { day, kwh, money, number, percent } from "@/lib/format";
import { t } from "@/lib/i18n";
import { IconAlertTriangle, IconCalculator, IconInfoCircle } from "@tabler/icons-react";
import { useState } from "react";

type Rules = {
  year: number;
  confirmed: boolean;
  checked_on: string;
  workplace_charging_exempt_until: string;
  company_car_electricity_excluded_until: string;
  electric_car_abatement_rate: number;
  electric_car_abatement_ceiling: number;
  electric_car_actual_abatement_rate: number;
  electric_car_actual_abatement_ceiling: number;
  eco_score_required_since: string;
  home_station_exempt_rate: number;
  home_station_ceiling: number;
  old_home_station_exempt_rate: number;
  old_home_station_ceiling: number;
  vat_rate: number;
  vat_electricity_deductible_share: number;
  sources: { label: string; url: string }[];
};

type EmployeeLine = {
  user_id: string;
  name: string;
  email: string;
  employee_number?: string | null;
  cost_center?: string | null;
  workplace_sessions: number;
  workplace_kwh: number;
  workplace_value: number;
  workplace_benefit: number;
  home_sessions: number;
  home_kwh: number;
  home_reimbursement: number;
  home_exempt: number;
  home_subject_to_contributions: number;
  company_car?: string | null;
  notes: string[];
};

type VehicleLine = {
  vehicle_id: string;
  name: string;
  license_plate?: string | null;
  energy: string;
  usage?: string | null;
  driver_name?: string | null;
  available_since?: string | null;
  workplace_kwh: number;
  home_kwh: number;
  public_kwh: number;
  abatement_rate?: number | null;
  abatement_ceiling?: number | null;
  electricity_in_benefit: boolean;
  notes: string[];
};

type VatLine = {
  month: string;
  sessions: number;
  energy_kwh: number;
  amount_including_vat: number;
  vat_amount: number;
  amount_excluding_vat: number;
};

type EnergyLine = {
  quarter: string;
  station_id: string;
  station_name: string;
  connector_id: number;
  current: string;
  sessions: number;
  energy_kwh: number;
  signed_sessions: number;
};

type Report = {
  from: string;
  to: string;
  currency: string;
  rules: Rules;
  employees: EmployeeLine[];
  vehicles: VehicleLine[];
  vat: VatLine[];
  renewable_energy: EnergyLine[];
  obligations: {
    key: string;
    title: string;
    description: string;
    deadline?: string | null;
    source: string;
  }[];
  disclaimer: string;
};

const sum = <T,>(rows: T[], pick: (row: T) => number) =>
  rows.reduce((total, row) => total + pick(row), 0);

export function FiscalScreen() {
  const currentYear = new Date().getFullYear();
  const [year, setYear] = useState(String(currentYear));
  const [price, setPrice] = useState("");
  const parameters = { year, referencePriceKwh: price || undefined };
  const [revision, refresh] = useRevision();
  const { data, loading, error } = useApi<Report>(`fiscal/fr${query(parameters)}`, revision);
  const years = Array.from({ length: 4 }, (_, index) => String(currentYear - index)).map(
    (value) => ({
      value,
      label: value,
    }),
  );

  return (
    <>
      <PageHeader
        title={t("Fiscalité France")}
        description={t(
          "Préparez la paie, la TVA et la déclaration d’électricité des points publics à partir des recharges supervisées.",
        )}
      />
      <div className="flex flex-wrap items-end gap-3">
        <Field className="w-32">
          <FieldLabel htmlFor="fiscal-year" className="text-xs text-muted-foreground">
            {t("Année")}
          </FieldLabel>
          <OptionSelect id="fiscal-year" value={year} onChange={setYear} options={years} />
        </Field>
        <Field className="w-56">
          <FieldLabel htmlFor="fiscal-price" className="text-xs text-muted-foreground">
            {t("Prix de référence du kWh (sessions gratuites)")}
          </FieldLabel>
          <Input
            id="fiscal-price"
            type="number"
            inputMode="decimal"
            min={0}
            max={10}
            step="0.0001"
            value={price}
            placeholder="0,2016"
            onChange={(event) => setPrice(event.target.value)}
          />
        </Field>
      </div>
      {error && !data ? (
        <ErrorState error={error} onRetry={refresh} />
      ) : loading && !data ? (
        <LoadingState rows={6} />
      ) : !data ? null : (
        <>
          <Alert>
            <IconInfoCircle />
            <AlertTitle>{t("Aide à la déclaration")}</AlertTitle>
            <AlertDescription>{data.disclaimer}</AlertDescription>
          </Alert>
          {!data.rules.confirmed && (
            <Alert variant="destructive">
              <IconAlertTriangle />
              <AlertTitle>{t("Barèmes {year} à confirmer", { year: data.rules.year })}</AlertTitle>
              <AlertDescription>
                {t(
                  "Les montants de cette année ne sont pas tous publiés ou vérifiés : les derniers barèmes connus sont repris. Contrôlez-les avant de déclarer.",
                )}
              </AlertDescription>
            </Alert>
          )}
          <Obligations report={data} />
          <Tabs defaultValue="payroll">
            <TabsList className="flex-wrap">
              <TabsTrigger value="payroll">{t("Paie")}</TabsTrigger>
              <TabsTrigger value="vehicles">{t("Véhicules de fonction")}</TabsTrigger>
              <TabsTrigger value="vat">{t("TVA")}</TabsTrigger>
              <TabsTrigger value="energy">{t("Électricité des points publics")}</TabsTrigger>
              <TabsTrigger value="rules">{t("Barèmes et sources")}</TabsTrigger>
            </TabsList>
            <TabsContent value="payroll" className="flex flex-col gap-3 pt-4">
              <div className="flex justify-end">
                <ExportButton
                  path="fiscal/fr/export/payroll"
                  parameters={parameters}
                  filename={`paie-recharge-${year}`}
                  label={t("Exporter pour la paie")}
                />
              </div>
              <Payroll report={data} />
            </TabsContent>
            <TabsContent value="vehicles" className="pt-4">
              <Vehicles report={data} />
            </TabsContent>
            <TabsContent value="vat" className="flex flex-col gap-3 pt-4">
              <div className="flex justify-end">
                <ExportButton
                  path="fiscal/fr/export/vat"
                  parameters={parameters}
                  filename={`tva-recharge-${year}`}
                  label={t("Exporter la TVA")}
                />
              </div>
              <Vat report={data} />
            </TabsContent>
            <TabsContent value="energy" className="flex flex-col gap-3 pt-4">
              <div className="flex justify-end">
                <ExportButton
                  path="fiscal/fr/export/renewable-energy"
                  parameters={parameters}
                  filename={`electricite-points-publics-${year}`}
                  label={t("Exporter l’électricité")}
                />
              </div>
              <Energy report={data} />
            </TabsContent>
            <TabsContent value="rules" className="pt-4">
              <RulesView rules={data.rules} currency={data.currency} />
            </TabsContent>
          </Tabs>
        </>
      )}
    </>
  );
}

function Obligations({ report }: { report: Report }) {
  return (
    <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-4">
      {report.obligations.map((obligation) => (
        <Card key={obligation.key} size="sm">
          <CardHeader>
            <CardTitle>{obligation.title}</CardTitle>
            {obligation.deadline && (
              <CardDescription>
                {/^\d{4}-\d{2}-\d{2}$/.test(obligation.deadline)
                  ? day(obligation.deadline)
                  : obligation.deadline}
              </CardDescription>
            )}
          </CardHeader>
          <CardContent className="flex flex-col gap-2 text-muted-foreground">
            <p>{obligation.description}</p>
            <a
              href={obligation.source}
              target="_blank"
              rel="noreferrer"
              className="text-primary underline-offset-4 hover:underline"
            >
              {t("Texte de référence")}
            </a>
          </CardContent>
        </Card>
      ))}
    </div>
  );
}

function Notes({ notes }: { notes: string[] }) {
  if (!notes.length) {
    return null;
  }
  return (
    <ul className="mt-1 list-disc pl-4 text-xs text-muted-foreground">
      {notes.map((note) => (
        <li key={note}>{note}</li>
      ))}
    </ul>
  );
}

function Payroll({ report }: { report: Report }) {
  const rows = report.employees;
  const currency = report.currency;
  if (!rows.length) {
    return (
      <EmptyState
        icon={<IconCalculator />}
        title={t("Aucune recharge de salarié sur la période")}
        description={t("Les recharges au travail et au domicile des salariés apparaîtront ici.")}
      />
    );
  }
  return (
    <Table aria-label={t("Éléments de paie par salarié")}>
      <TableHeader>
        <TableRow>
          <TableHead>{t("Salarié")}</TableHead>
          <TableHead className="text-right">{t("Au travail")}</TableHead>
          <TableHead className="text-right">{t("Valeur")}</TableHead>
          <TableHead className="text-right">{t("Avantage en nature")}</TableHead>
          <TableHead className="text-right">{t("Au domicile")}</TableHead>
          <TableHead className="text-right">{t("Remboursement")}</TableHead>
          <TableHead className="text-right">{t("Exonéré")}</TableHead>
          <TableHead className="text-right">{t("Soumis à cotisations")}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {rows.map((row) => (
          <TableRow key={row.user_id} className="align-top">
            <TableCell className="max-w-80 whitespace-normal">
              <p className="font-medium">{row.name}</p>
              <p className="text-xs text-muted-foreground">
                {[row.employee_number, row.cost_center, row.company_car]
                  .filter(Boolean)
                  .join(" · ") || row.email}
              </p>
              <Notes notes={row.notes} />
            </TableCell>
            <TableCell className="text-right tabular-nums">{kwh(row.workplace_kwh, 1)}</TableCell>
            <TableCell className="text-right tabular-nums">
              {money(row.workplace_value, currency)}
            </TableCell>
            <TableCell className="text-right font-medium tabular-nums">
              {money(row.workplace_benefit, currency)}
            </TableCell>
            <TableCell className="text-right tabular-nums">
              {row.home_kwh ? kwh(row.home_kwh, 1) : "—"}
            </TableCell>
            <TableCell className="text-right tabular-nums">
              {money(row.home_reimbursement, currency)}
            </TableCell>
            <TableCell className="text-right tabular-nums">
              {money(row.home_exempt, currency)}
            </TableCell>
            <TableCell className="text-right font-medium tabular-nums">
              {money(row.home_subject_to_contributions, currency)}
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
      <TableFooter>
        <TableRow>
          <TableCell>{t("Total")}</TableCell>
          <TableCell className="text-right tabular-nums">
            {kwh(
              sum(rows, (row) => row.workplace_kwh),
              1,
            )}
          </TableCell>
          <TableCell className="text-right tabular-nums">
            {money(
              sum(rows, (row) => row.workplace_value),
              currency,
            )}
          </TableCell>
          <TableCell className="text-right tabular-nums">
            {money(
              sum(rows, (row) => row.workplace_benefit),
              currency,
            )}
          </TableCell>
          <TableCell className="text-right tabular-nums">
            {kwh(
              sum(rows, (row) => row.home_kwh),
              1,
            )}
          </TableCell>
          <TableCell className="text-right tabular-nums">
            {money(
              sum(rows, (row) => row.home_reimbursement),
              currency,
            )}
          </TableCell>
          <TableCell className="text-right tabular-nums">
            {money(
              sum(rows, (row) => row.home_exempt),
              currency,
            )}
          </TableCell>
          <TableCell className="text-right tabular-nums">
            {money(
              sum(rows, (row) => row.home_subject_to_contributions),
              currency,
            )}
          </TableCell>
        </TableRow>
      </TableFooter>
    </Table>
  );
}

function Vehicles({ report }: { report: Report }) {
  if (!report.vehicles.length) {
    return (
      <EmptyState
        icon={<IconCalculator />}
        title={t("Aucun véhicule de l’entreprise")}
        description={t(
          "Déclarez les véhicules de fonction dans Véhicules : énergie, usage et date de mise à disposition.",
        )}
      />
    );
  }
  return (
    <Table aria-label={t("Véhicules de fonction")}>
      <TableHeader>
        <TableRow>
          <TableHead>{t("Véhicule")}</TableHead>
          <TableHead>{t("Conducteur")}</TableHead>
          <TableHead className="text-right">{t("Travail / domicile / public")}</TableHead>
          <TableHead className="text-right">{t("Abattement")}</TableHead>
          <TableHead>{t("Électricité dans l’avantage")}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {report.vehicles.map((row) => (
          <TableRow key={row.vehicle_id} className="align-top">
            <TableCell className="max-w-80 whitespace-normal">
              <p className="font-medium">{row.name}</p>
              <p className="text-xs text-muted-foreground">
                {[
                  row.license_plate,
                  row.energy,
                  row.available_since ? day(row.available_since) : null,
                ]
                  .filter(Boolean)
                  .join(" · ")}
              </p>
              <Notes notes={row.notes} />
            </TableCell>
            <TableCell>{row.driver_name || "—"}</TableCell>
            <TableCell className="text-right tabular-nums">
              {kwh(row.workplace_kwh, 0)} / {kwh(row.home_kwh, 0)} / {kwh(row.public_kwh, 0)}
            </TableCell>
            <TableCell className="text-right tabular-nums">
              {row.abatement_rate
                ? t("{rate}, plafond {ceiling}", {
                    rate: percent(row.abatement_rate * 100),
                    ceiling: money(row.abatement_ceiling, report.currency),
                  })
                : "—"}
            </TableCell>
            <TableCell>{row.electricity_in_benefit ? t("Oui") : t("Non")}</TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

function Vat({ report }: { report: Report }) {
  const rows = report.vat;
  const currency = report.currency;
  return (
    <>
      <p className="text-sm text-muted-foreground">
        {t(
          "Les prix des sessions sont supposés TTC, au taux de {rate}. La TVA sur l’électricité de vos propres véhicules reste déductible à {share} sur facture.",
          {
            rate: percent(report.rules.vat_rate * 100),
            share: percent(report.rules.vat_electricity_deductible_share * 100),
          },
        )}
      </p>
      <Table aria-label={t("TVA collectée par mois")}>
        <TableHeader>
          <TableRow>
            <TableHead>{t("Mois")}</TableHead>
            <TableHead className="text-right">{t("Sessions facturées")}</TableHead>
            <TableHead className="text-right">{t("Énergie")}</TableHead>
            <TableHead className="text-right">{t("Montant TTC")}</TableHead>
            <TableHead className="text-right">{t("TVA")}</TableHead>
            <TableHead className="text-right">{t("Montant HT")}</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {rows.map((row) => (
            <TableRow key={row.month}>
              <TableCell>{row.month}</TableCell>
              <TableCell className="text-right tabular-nums">{number(row.sessions)}</TableCell>
              <TableCell className="text-right tabular-nums">{kwh(row.energy_kwh, 1)}</TableCell>
              <TableCell className="text-right tabular-nums">
                {money(row.amount_including_vat, currency)}
              </TableCell>
              <TableCell className="text-right tabular-nums">
                {money(row.vat_amount, currency)}
              </TableCell>
              <TableCell className="text-right tabular-nums">
                {money(row.amount_excluding_vat, currency)}
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
        <TableFooter>
          <TableRow>
            <TableCell>{t("Total")}</TableCell>
            <TableCell className="text-right tabular-nums">
              {number(sum(rows, (row) => row.sessions))}
            </TableCell>
            <TableCell className="text-right tabular-nums">
              {kwh(
                sum(rows, (row) => row.energy_kwh),
                1,
              )}
            </TableCell>
            <TableCell className="text-right tabular-nums">
              {money(
                sum(rows, (row) => row.amount_including_vat),
                currency,
              )}
            </TableCell>
            <TableCell className="text-right tabular-nums">
              {money(
                sum(rows, (row) => row.vat_amount),
                currency,
              )}
            </TableCell>
            <TableCell className="text-right tabular-nums">
              {money(
                sum(rows, (row) => row.amount_excluding_vat),
                currency,
              )}
            </TableCell>
          </TableRow>
        </TableFooter>
      </Table>
    </>
  );
}

function Energy({ report }: { report: Report }) {
  const rows = report.renewable_energy;
  if (!rows.length) {
    return (
      <EmptyState
        icon={<IconCalculator />}
        title={t("Aucun point de recharge ouvert au public")}
        description={t(
          "Les quantités d’électricité des bornes publiques apparaîtront ici, par trimestre.",
        )}
      />
    );
  }
  return (
    <Table aria-label={t("Électricité des points publics par trimestre")}>
      <TableHeader>
        <TableRow>
          <TableHead>{t("Trimestre")}</TableHead>
          <TableHead>{t("Point de recharge")}</TableHead>
          <TableHead>{t("Courant")}</TableHead>
          <TableHead className="text-right">{t("Sessions")}</TableHead>
          <TableHead className="text-right">{t("Énergie")}</TableHead>
          <TableHead className="text-right">{t("Relevés signés")}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {rows.map((row) => (
          <TableRow key={`${row.quarter}-${row.station_id}-${row.connector_id}`}>
            <TableCell>{row.quarter}</TableCell>
            <TableCell>
              {row.station_name} · {row.connector_id}
            </TableCell>
            <TableCell>{row.current}</TableCell>
            <TableCell className="text-right tabular-nums">{number(row.sessions)}</TableCell>
            <TableCell className="text-right tabular-nums">{kwh(row.energy_kwh, 1)}</TableCell>
            <TableCell className="text-right tabular-nums">{number(row.signed_sessions)}</TableCell>
          </TableRow>
        ))}
      </TableBody>
      <TableFooter>
        <TableRow>
          <TableCell colSpan={3}>{t("Total")}</TableCell>
          <TableCell className="text-right tabular-nums">
            {number(sum(rows, (row) => row.sessions))}
          </TableCell>
          <TableCell className="text-right tabular-nums">
            {kwh(
              sum(rows, (row) => row.energy_kwh),
              1,
            )}
          </TableCell>
          <TableCell className="text-right tabular-nums">
            {number(sum(rows, (row) => row.signed_sessions))}
          </TableCell>
        </TableRow>
      </TableFooter>
    </Table>
  );
}

function RulesView({ rules, currency }: { rules: Rules; currency: string }) {
  const items = [
    [
      t("Recharge au travail sans avantage en nature jusqu’au"),
      day(rules.workplace_charging_exempt_until),
    ],
    [
      t("Électricité d’un véhicule de fonction électrique hors avantage jusqu’au"),
      day(rules.company_car_electricity_excluded_until),
    ],
    [
      t("Abattement véhicule 100 % électrique (forfait)"),
      t("{rate}, plafond {ceiling}", {
        rate: percent(rules.electric_car_abatement_rate * 100),
        ceiling: money(rules.electric_car_abatement_ceiling, currency),
      }),
    ],
    [
      t("Abattement véhicule 100 % électrique (frais réels)"),
      t("{rate}, plafond {ceiling}", {
        rate: percent(rules.electric_car_actual_abatement_rate * 100),
        ceiling: money(rules.electric_car_actual_abatement_ceiling, currency),
      }),
    ],
    [
      t("Score environnemental exigé pour une mise à disposition depuis le"),
      day(rules.eco_score_required_since),
    ],
    [
      t("Borne au domicile conservée par le salarié (moins de 5 ans)"),
      t("{rate}, plafond {ceiling}", {
        rate: percent(rules.home_station_exempt_rate * 100),
        ceiling: money(rules.home_station_ceiling, currency),
      }),
    ],
    [
      t("Borne au domicile conservée par le salarié (plus de 5 ans)"),
      t("{rate}, plafond {ceiling}", {
        rate: percent(rules.old_home_station_exempt_rate * 100),
        ceiling: money(rules.old_home_station_ceiling, currency),
      }),
    ],
    [t("Taux de TVA sur la recharge"), percent(rules.vat_rate * 100)],
  ];
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <Card>
        <CardHeader>
          <CardTitle>{t("Barèmes {year}", { year: rules.year })}</CardTitle>
          <CardDescription>
            {t("Vérifiés le {date}", { date: day(rules.checked_on) })}
          </CardDescription>
        </CardHeader>
        <CardContent>
          <dl className="grid gap-3 text-sm">
            {items.map(([label, value]) => (
              <div key={label} className="flex justify-between gap-4 border-b pb-2 last:border-0">
                <dt className="text-muted-foreground">{label}</dt>
                <dd className="text-right font-medium tabular-nums">{value}</dd>
              </div>
            ))}
          </dl>
        </CardContent>
      </Card>
      <Card>
        <CardHeader>
          <CardTitle>{t("Sources")}</CardTitle>
        </CardHeader>
        <CardContent>
          <ul className="flex flex-col gap-2 text-sm">
            {rules.sources.map((source) => (
              <li key={source.url}>
                <a
                  href={source.url}
                  target="_blank"
                  rel="noreferrer"
                  className="text-primary underline-offset-4 hover:underline"
                >
                  {source.label}
                </a>
              </li>
            ))}
          </ul>
        </CardContent>
      </Card>
    </div>
  );
}
