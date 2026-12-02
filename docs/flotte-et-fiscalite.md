# Flotte d’entreprise et fiscalité française

Ce guide décrit les fonctions B2B : le suivi des recharges par salarié et par véhicule, la réattribution des badges par les RH et l’aide à la déclaration fiscale en France.

## Rôles

| Rôle | Flotte | Badges | Fiscalité |
| --- | --- | --- | --- |
| Administrateur | Tout l’espace | Attribuer, réattribuer, bloquer | Lecture et exports |
| Exploitant | Tout l’espace | Attribuer, réattribuer, bloquer | Lecture et exports |
| Lecteur | Tout l’espace, en lecture | Historique | Lecture et exports |
| Gestionnaire de flotte (`MANAGER`) | Son équipe | Réattribuer dans son équipe, historique | — |
| Conducteur | — | — | — |

L’équipe d’un gestionnaire comprend les salariés dont il est le **responsable**, directement ou à travers d’autres responsables, et lui-même. Dans les écrans conducteur (sessions, factures, véhicules), un gestionnaire ne voit que ses propres recharges.

Dans **Utilisateurs et rôles**, chaque fiche porte un responsable, un centre de coût et un matricule. Le responsable doit être un gestionnaire ou un administrateur actif. Le serveur refuse les boucles hiérarchiques. L’import et l’export CSV des utilisateurs ont les colonnes `matricule`, `centre_de_cout` et `responsable` (adresse du responsable).

## Véhicules et lieux de recharge

Un véhicule de l’entreprise se déclare dans **Véhicules** avec :

- la propriété : personnel ou entreprise ;
- l’usage : de fonction, de service ou partagé ;
- la motorisation : 100 % électrique ou hybride rechargeable ;
- le centre de coût, la date de mise à disposition et l’éligibilité au score environnemental.

Un conducteur ne peut ni modifier ni supprimer un véhicule de l’entreprise qui lui est attribué.

Une session est rattachée au véhicule choisi au démarrage, sinon au seul véhicule de l’entreprise du conducteur. Le lieu de recharge vient du site :

- **domicile** : le site désigne le salarié chez qui la borne est installée (champ *Domicile du salarié*). Le prix du kWh payé par ce salarié sert au remboursement. Un tel site ne peut pas être public ;
- **public** : le site est publié aux partenaires d’itinérance ;
- **travail** : tous les autres sites.

## Écran Flotte et salariés

Le tableau de bord présente, pour une période d’au plus un an :

- l’énergie, le coût, la durée de branchement, les salariés et véhicules actifs, la répartition travail, domicile et public ;
- un tableau par salarié avec ses badges, ses véhicules et sa dernière recharge ;
- un tableau par véhicule ;
- l’énergie par mois, l’heure de début des recharges, les totaux par lieu, centre de coût et site ;
- le détail des sessions et un export CSV.

API : `GET /api/v1/fleet`, `/api/v1/fleet/sessions`, `/api/v1/fleet/export` et `/api/v1/fleet/employees` (paramètres `from`, `to`, `userId`, `vehicleId`).

## Réattribution d’un badge

Depuis **Badges** ou depuis l’écran flotte, **Réattribuer à un autre salarié** transfère le badge en une seule étape. Un motif est facultatif. Le badge peut aussi être bloqué jusqu’à sa remise. Les sessions déjà effectuées restent à l’ancien titulaire. La réattribution est refusée pendant une session en cours et pour les badges de véhicule. Chaque attribution, retrait ou réattribution est inscrit dans l’**historique des titulaires** et dans le journal d’audit (`TOKEN_REASSIGN`).

API : `POST /api/v1/tokens/{uid}/reassign` avec `{ "userId", "reason", "disable" }`, et `GET /api/v1/tokens/{uid}/history`.

## Fiscalité France

L’écran **Fiscalité France** prépare, pour une année civile :

- **la paie** : par salarié, la valeur de la recharge au travail et l’avantage en nature correspondant, puis le remboursement de la recharge au domicile, séparé en part exonérée et part soumise à cotisations ;
- **les véhicules de fonction** : l’abattement applicable et le traitement de l’électricité dans l’avantage en nature ;
- **la TVA collectée** par mois. Les prix des sessions sont supposés TTC à 20 % ;
- **l’électricité des points ouverts au public** par trimestre, point et type de courant (AC ou DC), avec le nombre de relevés signés, pour la déclaration de l’électricité renouvelable ;
- **les obligations** à venir et les textes de référence.

Les exports CSV sont `GET /api/v1/fiscal/fr/export/payroll`, `/vat` et `/renewable-energy`. Les barèmes d’une année sont donnés par `GET /api/v1/fiscal/fr/rules/{year}`. Un prix de référence du kWh (`referencePriceKwh`) valorise les sessions gratuites.

### Règles appliquées (vérifiées le 2 décembre 2026)

| Sujet | Règle |
| --- | --- |
| Recharge sur le lieu de travail | Pas d’avantage en nature jusqu’au 31 décembre 2027. |
| Véhicule de fonction 100 % électrique | Électricité payée par l’employeur hors avantage en nature jusqu’au 31 décembre 2027. |
| Abattement véhicule 100 % électrique (2026) | 70 %, plafond 4 641,60 € au forfait ; 50 %, plafond 2 026,30 € aux frais réels. Score environnemental exigé pour les véhicules mis à disposition depuis le 1er février 2025. |
| Recharge au domicile | Aucun forfait : le remboursement doit être justifié (kWh × prix réel). Pour un hybride rechargeable, seule la part professionnelle est exonérée. |
| Borne au domicile conservée par le salarié (2026) | 50 %, plafond 1 057,10 € si elle a moins de 5 ans ; 75 %, plafond 1 585,50 € au-delà. |
| TVA | 20 % sur la recharge. TVA sur l’électricité des véhicules de l’entreprise déductible à 100 %. |
| Électricité des points publics | Déclaration trimestrielle (dispositif TIRUERT / IRICC) ; points DC selon l’arrêté du 30 octobre 2025. |
| Facturation électronique | Réception obligatoire pour toutes les entreprises au 1er septembre 2026 ; émission au 1er septembre 2027 pour les PME. |

Les barèmes 2025 sont des estimations marquées « à confirmer ». Pour une année dont les montants ne sont pas encore connus, le serveur reprend les derniers barèmes et l’écran l’indique. Les règles sont définies dans `ev-server/src/main/kotlin/fr/codetics/ev_server/services/fiscal/FrenchTaxRules.kt` : mettez-les à jour à chaque publication.

> Cet écran est une aide à la déclaration. Il ne remplace ni un expert-comptable ni le gestionnaire de paie. Plusieurs montants viennent de sources secondaires : vérifiez-les sur les textes officiels avant toute déclaration.

### Sources

- [URSSAF : avantage en nature véhicule et borne de recharge](https://www.urssaf.fr/accueil/actualites/an-vehicule-borne-recharge.html)
- [Qovoltis : remboursement des frais de recharge au domicile](https://www.qovoltis.com/actualites/remboursement-forfaitaire-frais-recharge-domicile-urssaf)
- [Ma Borne Auto : avantage en nature borne, barèmes 2026](https://maborneauto.com/pro/avantage-en-nature-borne-urssaf-employeur-2026/)
- [Chargiz : recharge sur le lieu de travail en 2026](https://chargiz.io/recharge-sur-site-de-travail-zero-avantage-en-nature-en-2026/)
- [AIDA (Ineris) : arrêté du 30 octobre 2025 sur la déclaration des quantités d’électricité](https://aida.ineris.fr/reglementation/arrete-301025-relatif-a-declaration-dematerialisee-quantites-delectricite-consommees)
- [Consultation publique IRICC (mai 2025)](https://www.consultations-publiques.developpement-durable.gouv.fr/IMG/pdf/20250512_-_dossier_de_consultation_iricc.pdf)
- [economie.gouv.fr : facturation électronique](https://www.economie.gouv.fr/node/3241932)
- [Service-public.fr Entreprendre : calendrier de la facturation électronique](https://entreprendre.service-public.gouv.fr/actualites/A18953?lang=fr)
- [BOFiP : droits à déduction de la TVA](https://bofip.impots.gouv.fr/bofip/14836-PGP.html/identifiant=BOI-RES-TVA-000232-20260114)
- [Beev : TVA et voiture électrique](https://www.beev.co/blog/fiscalite/tva-voiture/)
