"use client";

import { Button } from "@/components/ui/button";
import { Field, FieldContent, FieldDescription, FieldLabel } from "@/components/ui/field";
import { Switch } from "@/components/ui/switch";
import { Textarea } from "@/components/ui/textarea";
import { EntityPicker } from "@/features/shared/entity-picker";
import { FormDialog } from "@/features/shared/form-dialog";
import { EmptyState, ErrorState, LoadingState } from "@/features/shared/states";
import { useAction } from "@/features/shared/use-action";
import { useApi } from "@/hooks/use-api";
import { api } from "@/lib/api";
import { date } from "@/lib/format";
import { t } from "@/lib/i18n";
import { IconArrowRight, IconHistory } from "@tabler/icons-react";
import { useState } from "react";
import type { Badge } from "./badge-types";

type Assignment = {
  id: string;
  token_uid: string;
  from_user_name?: string | null;
  to_user_name?: string | null;
  actor_name?: string | null;
  reason?: string | null;
  created_at: string;
};

/** HR hands a badge over to another employee in one step, with a reason kept in the badge's history. */
export function BadgeReassignDialog({
  badge,
  onClose,
  onDone,
}: {
  badge: Badge | null;
  onClose: () => void;
  onDone: () => void;
}) {
  const action = useAction();
  const [recipient, setRecipient] = useState("");
  const [reason, setReason] = useState("");
  const [disable, setDisable] = useState(false);

  function close() {
    setRecipient("");
    setReason("");
    setDisable(false);
    onClose();
  }

  return (
    <FormDialog
      open={badge !== null}
      onOpenChange={(open) => !open && close()}
      title={t("Réattribuer le badge")}
      description={
        badge
          ? t("Badge {name}, aujourd’hui attribué à {holder}.", {
              name: badge.visual_id || badge.uid,
              holder: badge.user_name || t("personne"),
            })
          : undefined
      }
    >
      <div className="flex flex-col gap-4">
        <Field>
          <FieldLabel htmlFor="badge-recipient">{t("Nouveau titulaire")}</FieldLabel>
          <EntityPicker
            id="badge-recipient"
            source="employees"
            value={recipient}
            onChange={setRecipient}
          />
          <FieldDescription>
            {t(
              "Les sessions déjà effectuées restent attribuées à l’ancien titulaire. Impossible pendant une session en cours.",
            )}
          </FieldDescription>
        </Field>
        <Field>
          <FieldLabel htmlFor="badge-reason">{t("Motif (facultatif)")}</FieldLabel>
          <Textarea
            id="badge-reason"
            value={reason}
            maxLength={500}
            onChange={(event) => setReason(event.target.value)}
            placeholder={t("Départ, arrivée, changement de véhicule…")}
          />
        </Field>
        <Field orientation="horizontal">
          <Switch id="badge-disable" checked={disable} onCheckedChange={setDisable} />
          <FieldContent>
            <FieldLabel htmlFor="badge-disable">
              {t("Bloquer jusqu’à la remise du badge")}
            </FieldLabel>
            <FieldDescription>
              {t("Débloquez-le quand le nouveau titulaire l’a reçu.")}
            </FieldDescription>
          </FieldContent>
        </Field>
        <Button
          className="w-fit self-end"
          disabled={!recipient || action.busy}
          onClick={() =>
            badge &&
            action.run(
              "reassign",
              () =>
                api(`tokens/${encodeURIComponent(badge.uid)}/reassign`, {
                  method: "POST",
                  body: JSON.stringify({
                    userId: recipient,
                    reason: reason.trim() || undefined,
                    disable,
                  }),
                }),
              {
                success: t("Badge réattribué."),
                failure: t("Le badge n’a pas été réattribué"),
                onDone: () => {
                  close();
                  onDone();
                },
              },
            )
          }
        >
          {t("Réattribuer")}
        </Button>
      </div>
    </FormDialog>
  );
}

/** Who held a badge, who changed it and why. */
export function BadgeHistoryDialog({
  badge,
  onClose,
}: {
  badge: Badge | null;
  onClose: () => void;
}) {
  return (
    <FormDialog
      open={badge !== null}
      onOpenChange={(open) => !open && onClose()}
      title={t("Historique des titulaires")}
      description={badge ? t("Badge {name}", { name: badge.visual_id || badge.uid }) : undefined}
    >
      {badge && <BadgeHistory uid={badge.uid} />}
    </FormDialog>
  );
}

function BadgeHistory({ uid }: { uid: string }) {
  const { data, loading, error } = useApi<Assignment[]>(
    `tokens/${encodeURIComponent(uid)}/history`,
  );
  if (error && !data) {
    return <ErrorState error={error} />;
  }
  if (loading && !data) {
    return <LoadingState rows={3} />;
  }
  if (!data?.length) {
    return (
      <EmptyState
        icon={<IconHistory />}
        title={t("Aucun changement de titulaire")}
        description={t("Les attributions et réattributions apparaîtront ici.")}
      />
    );
  }
  return (
    <ol className="flex flex-col gap-3" aria-label={t("Historique des titulaires")}>
      {data.map((entry) => (
        <li key={entry.id} className="rounded-lg border p-3 text-sm">
          <p className="flex flex-wrap items-center gap-2 font-medium">
            <span>{entry.from_user_name || t("Sans titulaire")}</span>
            <IconArrowRight className="size-4 text-muted-foreground" aria-label={t("vers")} />
            <span>{entry.to_user_name || t("Sans titulaire")}</span>
          </p>
          <p className="text-muted-foreground">
            {t("{date}, par {actor}", {
              date: date(entry.created_at),
              actor: entry.actor_name || "—",
            })}
          </p>
          {entry.reason && <p className="mt-1">{entry.reason}</p>}
        </li>
      ))}
    </ol>
  );
}
