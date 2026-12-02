"use client";

import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import {
  ChartContainer,
  ChartTooltip,
  ChartTooltipContent,
  type ChartConfig,
} from "@/components/ui/chart";
import { Field, FieldLabel } from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { BadgeReassignDialog } from "@/features/badges/badge-reassign";
import type { Badge } from "@/features/badges/badge-types";
import { ExportButton } from "@/features/shared/csv-actions";
import { FormDialog } from "@/features/shared/form-dialog";
import { PageHeader } from "@/features/shared/page-header";
import { EmptyState, ErrorState, LoadingState } from "@/features/shared/states";
import { canReassignBadges, useWorkspace } from "@/features/workspace/workspace-context";
import { useApi, useRevision } from "@/hooks/use-api";
import { query } from "@/lib/api";
import { date, day, kwh, money, number } from "@/lib/format";
import { t } from "@/lib/i18n";
import { IconCarSuv, IconUsers } from "@tabler/icons-react";
import { useState } from "react";
import { Bar, BarChart, CartesianGrid, XAxis, YAxis } from "recharts";

type Group = { key: string; label: string; sessions: number; energy_kwh: number; cost: number };

type Employee = {
  user_id: string;
  name: string;
  email: string;
  role: string;
  employee_number?: string | null;
  cost_center?: string | null;
  manager_name?: string | null;
  badges: string[];
  vehicles: string[];
  sessions: number;
  energy_kwh: number;
  cost: number;
  home_kwh: number;
  last_session_at?: string | null;
};

type Vehicle = {
  vehicle_id: string;
  name: string;
  license_plate?: string | null;
  make?: string | null;
  model?: string | null;
  ownership: string;
  usage?: string | null;
  energy: string;
  cost_center?: string | null;
  driver_name?: string | null;
  sessions: number;
  energy_kwh: number;
  cost: number;
  last_session_at?: string | null;
};

type Fleet = {
  from: string;
  to: string;
  currency: string;
  scope: "team" | "workspace";
  totals: {
    sessions: number;
    energy_kwh: number;
    cost: number;
    duration_hours: number;
    active_drivers: number;
    active_vehicles: number;
    average_session_kwh: number;
    workplace_kwh: number;
    home_kwh: number;
    public_kwh: number;
    unassigned_sessions: number;
  };
  months: Group[];
  employees: Employee[];
  vehicles: Vehicle[];
  cost_centers: Group[];
  sites: Group[];
  places: Group[];
  hours: number[];
};

type Session = {
  id: number;
  station_id: string;
  connector_id: number;
  started_at: string;
  stopped_at?: string | null;
  energy_kwh?: number | null;
  price?: number | null;
  currency?: string | null;
  token_uid?: string | null;
};

const iso = (value: Date) =>
  `${value.getFullYear()}-${String(value.getMonth() + 1).padStart(2, "0")}-${String(value.getDate()).padStart(2, "0")}`;

function presets() {
  const today = new Date();
  const year = today.getFullYear();
  const month = today.getMonth();
  return [
    { key: "month", label: t("Ce mois-ci"), from: iso(new Date(year, month, 1)), to: iso(today) },
    {
      key: "last-month",
      label: t("Mois dernier"),
      from: iso(new Date(year, month - 1, 1)),
      to: iso(new Date(year, month, 0)),
    },
    {
      key: "year",
      label: t("Depuis le 1er janvier"),
      from: iso(new Date(year, 0, 1)),
      to: iso(today),
    },
    {
      key: "twelve",
      label: t("12 derniers mois"),
      from: iso(new Date(year, month - 11, 1)),
      to: iso(today),
    },
  ];
}

const usageLabels = (): Record<string, string> => ({
  FUNCTION: t("Véhicule de fonction"),
  SERVICE: t("Véhicule de service"),
  POOL: t("Véhicule partagé"),
});

export function FleetScreen() {
  const user = useWorkspace();
  const ranges = presets();
  const [from, setFrom] = useState(ranges[2].from);
  const [to, setTo] = useState(ranges[2].to);
  const parameters = { from, to };
  const [revision, refresh] = useRevision();
  const { data, loading, error } = useApi<Fleet>(`fleet${query(parameters)}`, revision);
  const [detail, setDetail] = useState<{
    title: string;
    userId?: string;
    vehicleId?: string;
  } | null>(null);
  const [reassigning, setReassigning] = useState<Badge | null>(null);
  const team = data?.scope === "team";

  return (
    <>
      <PageHeader
        title={t("Flotte et salariés")}
        description={
          user.role === "MANAGER"
            ? t("Les recharges des salariés de votre équipe et de leurs véhicules.")
            : t("Les recharges de chaque salarié et de chaque véhicule, et l’usage de la flotte.")
        }
        actions={
          <ExportButton
            path="fleet/export"
            parameters={parameters}
            filename={`flotte-${from}-${to}`}
          />
        }
      />
      <div className="flex flex-wrap items-end gap-3">
        <Field className="w-40">
          <FieldLabel htmlFor="fleet-from" className="text-xs text-muted-foreground">
            {t("Du")}
          </FieldLabel>
          <Input
            id="fleet-from"
            type="date"
            value={from}
            max={to}
            onChange={(event) => setFrom(event.target.value)}
          />
        </Field>
        <Field className="w-40">
          <FieldLabel htmlFor="fleet-to" className="text-xs text-muted-foreground">
            {t("Au")}
          </FieldLabel>
          <Input
            id="fleet-to"
            type="date"
            value={to}
            min={from}
            onChange={(event) => setTo(event.target.value)}
          />
        </Field>
        <div className="flex flex-wrap gap-2" role="group" aria-label={t("Périodes")}>
          {ranges.map((range) => (
            <Button
              key={range.key}
              variant={range.from === from && range.to === to ? "default" : "outline"}
              size="sm"
              onClick={() => {
                setFrom(range.from);
                setTo(range.to);
              }}
            >
              {range.label}
            </Button>
          ))}
        </div>
      </div>
      {error && !data ? (
        <ErrorState error={error} onRetry={refresh} />
      ) : loading && !data ? (
        <LoadingState rows={6} />
      ) : !data ? null : (
        <>
          <Totals data={data} />
          <Tabs defaultValue="employees">
            <TabsList>
              <TabsTrigger value="employees">{t("Salariés")}</TabsTrigger>
              <TabsTrigger value="vehicles">{t("Véhicules")}</TabsTrigger>
              <TabsTrigger value="usage">{t("Usage")}</TabsTrigger>
            </TabsList>
            <TabsContent value="employees" className="pt-4">
              <Employees
                data={data}
                reassign={canReassignBadges(user)}
                onSessions={(employee) =>
                  setDetail({ title: employee.name, userId: employee.user_id })
                }
                onReassign={(employee, uid) =>
                  setReassigning({
                    uid,
                    user_id: employee.user_id,
                    user_name: employee.name,
                    type: "RFID",
                    enabled: true,
                    expires_at: null,
                  })
                }
              />
            </TabsContent>
            <TabsContent value="vehicles" className="pt-4">
              <Vehicles
                data={data}
                onSessions={(vehicle) =>
                  setDetail({ title: vehicle.name, vehicleId: vehicle.vehicle_id })
                }
              />
            </TabsContent>
            <TabsContent value="usage" className="pt-4">
              <Usage data={data} />
            </TabsContent>
          </Tabs>
          {team && (
            <p className="text-xs text-muted-foreground">
              {t(
                "Vous voyez les salariés qui vous sont rattachés, directement ou par leurs responsables.",
              )}
            </p>
          )}
        </>
      )}
      <FormDialog
        open={detail !== null}
        onOpenChange={(open) => !open && setDetail(null)}
        title={detail ? t("Recharges de {name}", { name: detail.title }) : ""}
        description={t("Du {from} au {to}", { from: day(from), to: day(to) })}
        wide
      >
        {detail && (
          <Sessions from={from} to={to} userId={detail.userId} vehicleId={detail.vehicleId} />
        )}
      </FormDialog>
      <BadgeReassignDialog
        badge={reassigning}
        onClose={() => setReassigning(null)}
        onDone={refresh}
      />
    </>
  );
}

function Stat({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return (
    <Card size="sm">
      <CardHeader>
        <CardDescription>{label}</CardDescription>
        <CardTitle className="text-2xl tabular-nums">{value}</CardTitle>
        {hint && <p className="text-xs text-muted-foreground">{hint}</p>}
      </CardHeader>
    </Card>
  );
}

function Totals({ data }: { data: Fleet }) {
  const totals = data.totals;
  return (
    <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
      <Stat
        label={t("Énergie rechargée")}
        value={kwh(totals.energy_kwh, 0)}
        hint={t("{count} sessions · {average} par session", {
          count: number(totals.sessions),
          average: kwh(totals.average_session_kwh, 1),
        })}
      />
      <Stat
        label={t("Coût de la recharge")}
        value={money(totals.cost, data.currency)}
        hint={t("{hours} h de branchement", { hours: number(totals.duration_hours, 0) })}
      />
      <Stat
        label={t("Salariés et véhicules actifs")}
        value={`${number(totals.active_drivers)} · ${number(totals.active_vehicles)}`}
        hint={
          totals.unassigned_sessions
            ? t("{count} sessions sans salarié", { count: number(totals.unassigned_sessions) })
            : undefined
        }
      />
      <Stat
        label={t("Au domicile des salariés")}
        value={kwh(totals.home_kwh, 0)}
        hint={t("{work} au travail · {public} sur des bornes publiques", {
          work: kwh(totals.workplace_kwh, 0),
          public: kwh(totals.public_kwh, 0),
        })}
      />
    </div>
  );
}

function Employees({
  data,
  reassign,
  onSessions,
  onReassign,
}: {
  data: Fleet;
  reassign: boolean;
  onSessions: (employee: Employee) => void;
  onReassign: (employee: Employee, uid: string) => void;
}) {
  if (!data.employees.length) {
    return (
      <EmptyState
        icon={<IconUsers />}
        title={t("Aucun salarié")}
        description={t("Rattachez des salariés à un responsable depuis Utilisateurs et rôles.")}
      />
    );
  }
  return (
    <Table aria-label={t("Recharges par salarié")}>
      <TableHeader>
        <TableRow>
          <TableHead>{t("Salarié")}</TableHead>
          <TableHead>{t("Centre de coût")}</TableHead>
          <TableHead>{t("Badges")}</TableHead>
          <TableHead className="text-right">{t("Sessions")}</TableHead>
          <TableHead className="text-right">{t("Énergie")}</TableHead>
          <TableHead className="text-right">{t("Dont domicile")}</TableHead>
          <TableHead className="text-right">{t("Coût")}</TableHead>
          <TableHead>{t("Dernière recharge")}</TableHead>
          <TableHead>
            <span className="sr-only">{t("Actions")}</span>
          </TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {data.employees.map((employee) => (
          <TableRow key={employee.user_id}>
            <TableCell className="max-w-56">
              <p className="truncate font-medium">{employee.name}</p>
              <p className="truncate text-xs text-muted-foreground">
                {[employee.employee_number, employee.vehicles.join(", ")]
                  .filter(Boolean)
                  .join(" · ") || employee.email}
              </p>
            </TableCell>
            <TableCell>{employee.cost_center || "—"}</TableCell>
            <TableCell>
              <div className="flex flex-wrap gap-1">
                {employee.badges.length
                  ? employee.badges.map((uid) =>
                      reassign ? (
                        <Button
                          key={uid}
                          variant="outline"
                          size="xs"
                          onClick={() => onReassign(employee, uid)}
                          aria-label={t("Réattribuer le badge {uid}", { uid })}
                        >
                          {uid}
                        </Button>
                      ) : (
                        <span key={uid} className="font-mono text-xs">
                          {uid}
                        </span>
                      ),
                    )
                  : "—"}
              </div>
            </TableCell>
            <TableCell className="text-right tabular-nums">{number(employee.sessions)}</TableCell>
            <TableCell className="text-right tabular-nums">{kwh(employee.energy_kwh, 1)}</TableCell>
            <TableCell className="text-right tabular-nums">
              {employee.home_kwh ? kwh(employee.home_kwh, 1) : "—"}
            </TableCell>
            <TableCell className="text-right tabular-nums">
              {money(employee.cost, data.currency)}
            </TableCell>
            <TableCell>{employee.last_session_at ? date(employee.last_session_at) : "—"}</TableCell>
            <TableCell className="text-right">
              <Button
                variant="ghost"
                size="sm"
                onClick={() => onSessions(employee)}
                disabled={!employee.sessions}
              >
                {t("Sessions")}
              </Button>
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

function Vehicles({ data, onSessions }: { data: Fleet; onSessions: (vehicle: Vehicle) => void }) {
  const usages = usageLabels();
  if (!data.vehicles.length) {
    return (
      <EmptyState
        icon={<IconCarSuv />}
        title={t("Aucun véhicule de flotte")}
        description={t(
          "Déclarez les véhicules de l’entreprise dans Véhicules, avec leur conducteur attitré.",
        )}
      />
    );
  }
  return (
    <Table aria-label={t("Recharges par véhicule")}>
      <TableHeader>
        <TableRow>
          <TableHead>{t("Véhicule")}</TableHead>
          <TableHead>{t("Usage")}</TableHead>
          <TableHead>{t("Conducteur")}</TableHead>
          <TableHead className="text-right">{t("Sessions")}</TableHead>
          <TableHead className="text-right">{t("Énergie")}</TableHead>
          <TableHead className="text-right">{t("Coût")}</TableHead>
          <TableHead>{t("Dernière recharge")}</TableHead>
          <TableHead>
            <span className="sr-only">{t("Actions")}</span>
          </TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {data.vehicles.map((vehicle) => (
          <TableRow key={vehicle.vehicle_id}>
            <TableCell className="max-w-56">
              <p className="truncate font-medium">{vehicle.name}</p>
              <p className="truncate text-xs text-muted-foreground">
                {[vehicle.license_plate, [vehicle.make, vehicle.model].filter(Boolean).join(" ")]
                  .filter(Boolean)
                  .join(" · ") || "—"}
              </p>
            </TableCell>
            <TableCell>
              {vehicle.ownership === "COMPANY"
                ? `${usages[vehicle.usage ?? ""] ?? t("Véhicule de l’entreprise")} · ${vehicle.energy}`
                : t("Véhicule personnel")}
            </TableCell>
            <TableCell>{vehicle.driver_name || "—"}</TableCell>
            <TableCell className="text-right tabular-nums">{number(vehicle.sessions)}</TableCell>
            <TableCell className="text-right tabular-nums">{kwh(vehicle.energy_kwh, 1)}</TableCell>
            <TableCell className="text-right tabular-nums">
              {money(vehicle.cost, data.currency)}
            </TableCell>
            <TableCell>{vehicle.last_session_at ? date(vehicle.last_session_at) : "—"}</TableCell>
            <TableCell className="text-right">
              <Button
                variant="ghost"
                size="sm"
                onClick={() => onSessions(vehicle)}
                disabled={!vehicle.sessions}
              >
                {t("Sessions")}
              </Button>
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

function Usage({ data }: { data: Fleet }) {
  const monthConfig: ChartConfig = {
    energy: { label: t("Énergie (kWh)"), color: "var(--chart-1)" },
  };
  const hourConfig: ChartConfig = { sessions: { label: t("Sessions"), color: "var(--chart-2)" } };
  const months = data.months.map((month) => ({ month: month.label, energy: month.energy_kwh }));
  const hours = data.hours.map((count, hour) => ({ hour: `${hour} h`, sessions: count }));
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <Card>
        <CardHeader>
          <CardTitle>{t("Énergie par mois")}</CardTitle>
        </CardHeader>
        <CardContent>
          <ChartContainer config={monthConfig} className="aspect-auto h-64 w-full">
            <BarChart data={months} margin={{ left: 4, right: 4, top: 8 }}>
              <CartesianGrid vertical={false} />
              <XAxis dataKey="month" tickLine={false} axisLine={false} />
              <YAxis width={48} tickLine={false} axisLine={false} />
              <ChartTooltip content={<ChartTooltipContent />} />
              <Bar
                dataKey="energy"
                fill="var(--color-energy)"
                radius={[4, 4, 0, 0]}
                isAnimationActive={false}
              />
            </BarChart>
          </ChartContainer>
        </CardContent>
      </Card>
      <Card>
        <CardHeader>
          <CardTitle>{t("Heure de début des recharges")}</CardTitle>
          <CardDescription>
            {t("Pour dimensionner les bornes et répartir la puissance.")}
          </CardDescription>
        </CardHeader>
        <CardContent>
          <ChartContainer config={hourConfig} className="aspect-auto h-64 w-full">
            <BarChart data={hours} margin={{ left: 4, right: 4, top: 8 }}>
              <CartesianGrid vertical={false} />
              <XAxis dataKey="hour" tickLine={false} axisLine={false} interval={2} />
              <YAxis width={32} tickLine={false} axisLine={false} allowDecimals={false} />
              <ChartTooltip content={<ChartTooltipContent />} />
              <Bar
                dataKey="sessions"
                fill="var(--color-sessions)"
                radius={[4, 4, 0, 0]}
                isAnimationActive={false}
              />
            </BarChart>
          </ChartContainer>
        </CardContent>
      </Card>
      <GroupTable title={t("Par lieu de recharge")} rows={data.places} currency={data.currency} />
      <GroupTable
        title={t("Par centre de coût")}
        rows={data.cost_centers}
        currency={data.currency}
      />
      <GroupTable title={t("Par site")} rows={data.sites} currency={data.currency} />
    </div>
  );
}

function GroupTable({ title, rows, currency }: { title: string; rows: Group[]; currency: string }) {
  return (
    <Card>
      <CardHeader>
        <CardTitle>{title}</CardTitle>
      </CardHeader>
      <CardContent>
        {rows.length ? (
          <Table aria-label={title}>
            <TableHeader>
              <TableRow>
                <TableHead>{t("Regroupement")}</TableHead>
                <TableHead className="text-right">{t("Sessions")}</TableHead>
                <TableHead className="text-right">{t("Énergie")}</TableHead>
                <TableHead className="text-right">{t("Coût")}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {rows.map((row) => (
                <TableRow key={row.key}>
                  <TableCell className="max-w-48 truncate">{row.label}</TableCell>
                  <TableCell className="text-right tabular-nums">{number(row.sessions)}</TableCell>
                  <TableCell className="text-right tabular-nums">
                    {kwh(row.energy_kwh, 1)}
                  </TableCell>
                  <TableCell className="text-right tabular-nums">
                    {money(row.cost, currency)}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        ) : (
          <p className="text-sm text-muted-foreground">{t("Aucune donnée pour cette période")}</p>
        )}
      </CardContent>
    </Card>
  );
}

function Sessions({
  from,
  to,
  userId,
  vehicleId,
}: {
  from: string;
  to: string;
  userId?: string;
  vehicleId?: string;
}) {
  const { data, loading, error } = useApi<{ items: Session[]; total: number }>(
    `fleet/sessions${query({ from, to, userId, vehicleId, offset: 0, limit: 200 })}`,
  );
  if (error && !data) {
    return <ErrorState error={error} />;
  }
  if (loading && !data) {
    return <LoadingState rows={4} />;
  }
  return (
    <Table aria-label={t("Sessions")}>
      <TableHeader>
        <TableRow>
          <TableHead>{t("Début")}</TableHead>
          <TableHead>{t("Borne")}</TableHead>
          <TableHead>{t("Badge")}</TableHead>
          <TableHead className="text-right">{t("Énergie")}</TableHead>
          <TableHead className="text-right">{t("Coût")}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {(data?.items ?? []).map((session) => (
          <TableRow key={session.id}>
            <TableCell>{date(session.started_at)}</TableCell>
            <TableCell>
              {session.station_id} · {session.connector_id}
            </TableCell>
            <TableCell className="font-mono text-xs">{session.token_uid || "—"}</TableCell>
            <TableCell className="text-right tabular-nums">{kwh(session.energy_kwh, 2)}</TableCell>
            <TableCell className="text-right tabular-nums">
              {session.price === null || session.price === undefined
                ? "—"
                : money(session.price, session.currency)}
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}
