"use client";

import { FieldGroup } from "@/components/ui/field";
import { FormFooter } from "@/features/shared/form-footer";
import { FormPicker, FormSelect, FormSwitch, FormText } from "@/features/shared/form-fields";
import { compact, field as dataField, saveRecord } from "@/features/shared/records";
import { notify } from "@/features/shared/use-action";
import { api, errorMessage } from "@/lib/api";
import type { RecordItem, Row } from "@/lib/api-types";
import {
  asText,
  integerBetween,
  matches,
  maxLength,
  optionalNumber,
  required,
  rules,
  toNumber,
} from "@/lib/form";
import { t } from "@/lib/i18n";
import { revalidateLogic, useForm } from "@tanstack/react-form";
import { useState } from "react";

const power = (input: { value: string }) =>
  rules(optionalNumber(0, 1000, t("Valeur invalide.")))(input);

export function CarForm({
  record,
  mine,
  userId,
  onSaved,
}: {
  record: RecordItem | null;
  mine: boolean;
  userId?: string;
  onSaved: () => void;
}) {
  const [error, setError] = useState("");
  const form = useForm({
    defaultValues: {
      name: record?.name ?? "",
      userId: asText(dataField(record, "userId")) || userId || "",
      carCatalogId: asText(dataField(record, "carCatalogId")),
      licensePlate: asText(dataField(record, "licensePlate")),
      vin: asText(dataField(record, "vin")),
      make: asText(dataField(record, "make")),
      model: asText(dataField(record, "model")),
      batteryKwh: asText(dataField(record, "batteryKwh")),
      maxAcPowerKw: asText(dataField(record, "maxAcPowerKw")),
      maxDcPowerKw: asText(dataField(record, "maxDcPowerKw")),
      default: dataField(record, "default") === true,
      ownership: asText(dataField(record, "ownership")) || "PERSONAL",
      usage: asText(dataField(record, "usage")),
      energy: asText(dataField(record, "energy")) || "BEV",
      costCenter: asText(dataField(record, "costCenter")),
      availableSince: asText(dataField(record, "availableSince")),
      ecoScoreEligible: dataField(record, "ecoScoreEligible") === true,
    },
    validationLogic: revalidateLogic(),
    onSubmit: async ({ value }) => {
      setError("");
      const company = !mine && value.ownership === "COMPANY";
      const data = {
        ownership: company ? "COMPANY" : "PERSONAL",
        usage: company ? value.usage || undefined : undefined,
        energy: value.energy,
        costCenter: value.costCenter.trim() || undefined,
        availableSince: company ? value.availableSince || undefined : undefined,
        ecoScoreEligible: company ? value.ecoScoreEligible : undefined,
        userId: mine ? undefined : value.userId || undefined,
        carCatalogId: value.carCatalogId || undefined,
        licensePlate: value.licensePlate.trim().toUpperCase() || undefined,
        vin: value.vin.trim().toUpperCase() || undefined,
        make: value.make.trim() || undefined,
        model: value.model.trim() || undefined,
        batteryKwh: toNumber(value.batteryKwh),
        maxAcPowerKw: toNumber(value.maxAcPowerKw),
        maxDcPowerKw: toNumber(value.maxDcPowerKw),
        default: value.default,
      };
      const name =
        value.name.trim() ||
        [value.make, value.model].filter(Boolean).join(" ") ||
        value.licensePlate ||
        t("Véhicule");
      try {
        if (mine) {
          await api(record ? `account/cars/${record.id}` : "account/cars", {
            method: record ? "PUT" : "POST",
            body: JSON.stringify({ name, data: compact(data), revision: record?.revision }),
          });
        } else {
          await saveRecord("cars", record, name, data);
        }
        notify(record ? t("Véhicule enregistré.") : t("Véhicule ajouté."));
        onSaved();
      } catch (failure) {
        setError(errorMessage(failure, t("Impossible d’enregistrer le véhicule.")));
      }
    },
  });

  async function applyCatalog(id: string) {
    if (!id) {
      return;
    }
    try {
      const entry = await api<RecordItem<Row>>(`records/car-catalog/${id}`);
      const pick = (key: string) => asText((entry.data as Row)[key]);
      form.setFieldValue("make", pick("make"));
      form.setFieldValue("model", [pick("model"), pick("version")].filter(Boolean).join(" "));
      form.setFieldValue("batteryKwh", pick("batteryKwh"));
      form.setFieldValue("maxAcPowerKw", pick("maxAcPowerKw"));
      form.setFieldValue("maxDcPowerKw", pick("maxDcPowerKw"));
    } catch {
      return;
    }
  }

  return (
    <form
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        void form.handleSubmit();
      }}
    >
      <FieldGroup>
        <form.Field name="name" validators={{ onDynamic: rules(maxLength(200)) }}>
          {(field) => (
            <FormText
              field={field}
              label={t("Nom du véhicule (facultatif)")}
              placeholder={t("Voiture de service")}
            />
          )}
        </form.Field>
        {!mine && (
          <form.Field name="userId">
            {(field) => <FormPicker field={field} source="users" label={t("Conducteur")} />}
          </form.Field>
        )}
        <form.Field
          name="carCatalogId"
          listeners={{ onChange: ({ value }) => void applyCatalog(value) }}
        >
          {(field) => (
            <FormPicker
              field={field}
              source="car-catalog"
              label={t("Modèle du catalogue")}
              description={t("Remplit automatiquement les caractéristiques.")}
            />
          )}
        </form.Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <form.Field name="make" validators={{ onDynamic: rules(maxLength(100)) }}>
            {(field) => <FormText field={field} label={t("Fabricant")} />}
          </form.Field>
          <form.Field name="model" validators={{ onDynamic: rules(maxLength(100)) }}>
            {(field) => <FormText field={field} label={t("Modèle")} />}
          </form.Field>
          <form.Field name="licensePlate" validators={{ onDynamic: rules(maxLength(20)) }}>
            {(field) => <FormText field={field} label={t("Immatriculation")} />}
          </form.Field>
          <form.Field
            name="vin"
            validators={{
              onDynamic: rules(
                matches(
                  /^[A-HJ-NPR-Za-hj-npr-z0-9]{17}$/,
                  t("Le VIN contient 17 caractères (sans I, O ni Q)."),
                ),
              ),
            }}
          >
            {(field) => <FormText field={field} label={t("Numéro VIN")} maxLength={17} />}
          </form.Field>
        </div>
        <div className="grid gap-4 sm:grid-cols-3">
          <form.Field name="batteryKwh" validators={{ onDynamic: power }}>
            {(field) => (
              <FormText field={field} label={t("Batterie (kWh)")} type="number" min={0} />
            )}
          </form.Field>
          <form.Field name="maxAcPowerKw" validators={{ onDynamic: power }}>
            {(field) => (
              <FormText field={field} label={t("Puissance AC (kW)")} type="number" min={0} />
            )}
          </form.Field>
          <form.Field name="maxDcPowerKw" validators={{ onDynamic: power }}>
            {(field) => (
              <FormText field={field} label={t("Puissance DC (kW)")} type="number" min={0} />
            )}
          </form.Field>
        </div>
        <div className="grid gap-4 sm:grid-cols-3">
          {!mine && (
            <form.Field name="ownership">
              {(field) => (
                <FormSelect
                  field={field}
                  label={t("Propriété")}
                  options={[
                    { value: "PERSONAL", label: t("Véhicule personnel") },
                    { value: "COMPANY", label: t("Véhicule de l’entreprise") },
                  ]}
                />
              )}
            </form.Field>
          )}
          <form.Field name="energy">
            {(field) => (
              <FormSelect
                field={field}
                label={t("Motorisation")}
                options={[
                  { value: "BEV", label: t("100 % électrique") },
                  { value: "PHEV", label: t("Hybride rechargeable") },
                ]}
              />
            )}
          </form.Field>
          <form.Field name="costCenter" validators={{ onDynamic: rules(maxLength(100)) }}>
            {(field) => <FormText field={field} label={t("Centre de coût")} maxLength={100} />}
          </form.Field>
        </div>
        {!mine && (
          <form.Subscribe selector={(state) => state.values.ownership === "COMPANY"}>
            {(company) =>
              company && (
                <div className="grid gap-4 sm:grid-cols-3">
                  <form.Field name="usage">
                    {(field) => (
                      <FormSelect
                        field={field}
                        label={t("Usage")}
                        placeholder={t("Non précisé")}
                        options={[
                          { value: "FUNCTION", label: t("Véhicule de fonction") },
                          { value: "SERVICE", label: t("Véhicule de service") },
                          { value: "POOL", label: t("Véhicule partagé") },
                        ]}
                      />
                    )}
                  </form.Field>
                  <form.Field name="availableSince">
                    {(field) => (
                      <FormText field={field} label={t("Mis à disposition le")} type="date" />
                    )}
                  </form.Field>
                  <form.Field name="ecoScoreEligible">
                    {(field) => (
                      <FormSwitch
                        field={field}
                        label={t("Éligible au score environnemental")}
                        description={t(
                          "Exigé pour l’abattement des véhicules mis à disposition depuis le 1er février 2025.",
                        )}
                      />
                    )}
                  </form.Field>
                </div>
              )
            }
          </form.Subscribe>
        )}
        <form.Field name="default">
          {(field) => <FormSwitch field={field} label={t("Véhicule par défaut")} />}
        </form.Field>
        <form.Subscribe selector={(state) => state.isSubmitting}>
          {(submitting) => <FormFooter error={error} submitting={submitting} />}
        </form.Subscribe>
      </FieldGroup>
    </form>
  );
}

export function CatalogForm({
  record,
  onSaved,
}: {
  record: RecordItem | null;
  onSaved: () => void;
}) {
  const [error, setError] = useState("");
  const form = useForm({
    defaultValues: {
      make: asText(dataField(record, "make")),
      model: asText(dataField(record, "model")),
      version: asText(dataField(record, "version")),
      batteryKwh: asText(dataField(record, "batteryKwh")),
      maxAcPowerKw: asText(dataField(record, "maxAcPowerKw")),
      maxDcPowerKw: asText(dataField(record, "maxDcPowerKw")),
      rangeKm: asText(dataField(record, "rangeKm")),
      imageUrl: asText(dataField(record, "imageUrl")),
    },
    validationLogic: revalidateLogic(),
    onSubmit: async ({ value }) => {
      setError("");
      try {
        await saveRecord(
          "car-catalog",
          record,
          [value.make, value.model, value.version].filter(Boolean).join(" "),
          {
            ...asRow(record?.data),
            make: value.make.trim(),
            model: value.model.trim(),
            version: value.version.trim() || undefined,
            batteryKwh: toNumber(value.batteryKwh),
            maxAcPowerKw: toNumber(value.maxAcPowerKw),
            maxDcPowerKw: toNumber(value.maxDcPowerKw),
            rangeKm: toNumber(value.rangeKm),
            imageUrl: value.imageUrl.trim() || undefined,
          },
        );
        notify(t("Modèle de véhicule enregistré."));
        onSaved();
      } catch (failure) {
        setError(errorMessage(failure, t("Impossible d’enregistrer le modèle de véhicule.")));
      }
    },
  });
  return (
    <form
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        void form.handleSubmit();
      }}
    >
      <FieldGroup>
        <div className="grid gap-4 sm:grid-cols-3">
          <form.Field
            name="make"
            validators={{ onDynamic: rules(required(t("Fabricant requis.")), maxLength(100)) }}
          >
            {(field) => <FormText field={field} label={t("Fabricant")} required />}
          </form.Field>
          <form.Field
            name="model"
            validators={{ onDynamic: rules(required(t("Modèle requis.")), maxLength(100)) }}
          >
            {(field) => <FormText field={field} label={t("Modèle")} required />}
          </form.Field>
          <form.Field name="version" validators={{ onDynamic: rules(maxLength(100)) }}>
            {(field) => <FormText field={field} label={t("Version")} />}
          </form.Field>
          <form.Field name="batteryKwh" validators={{ onDynamic: power }}>
            {(field) => <FormText field={field} label={t("Batterie (kWh)")} type="number" />}
          </form.Field>
          <form.Field name="maxAcPowerKw" validators={{ onDynamic: power }}>
            {(field) => <FormText field={field} label={t("Puissance AC (kW)")} type="number" />}
          </form.Field>
          <form.Field name="maxDcPowerKw" validators={{ onDynamic: power }}>
            {(field) => <FormText field={field} label={t("Puissance DC (kW)")} type="number" />}
          </form.Field>
          <form.Field
            name="rangeKm"
            validators={{
              onDynamic: ({ value }) =>
                value && integerBetween(0, 5000, t("Autonomie invalide."))(value)
                  ? { message: t("Autonomie invalide.") }
                  : undefined,
            }}
          >
            {(field) => <FormText field={field} label={t("Autonomie (km)")} type="number" />}
          </form.Field>
        </div>
        <form.Field
          name="imageUrl"
          validators={{ onDynamic: rules(matches(/^https:\/\//, t("Adresse HTTPS requise."))) }}
        >
          {(field) => <FormText field={field} label={t("Image (adresse HTTPS)")} type="url" />}
        </form.Field>
        <form.Subscribe selector={(state) => state.isSubmitting}>
          {(submitting) => <FormFooter error={error} submitting={submitting} />}
        </form.Subscribe>
      </FieldGroup>
    </form>
  );
}

function asRow(value: unknown): Row {
  if (!value || typeof value !== "object") {
    return {};
  }
  const { externalId } = value as Row;
  return externalId ? { externalId } : {};
}
