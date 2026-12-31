# Changelog

## [3.4.0](https://github.com/hopps-app/hopps/compare/v3.3.0...v3.4.0) (2026-12-31)


### Features

* **bankimport:** delete bank import files on undo, for failed imports and leftovers ([#1024](https://github.com/hopps-app/hopps/issues/1024)) ([a5c3e16](https://github.com/hopps-app/hopps/commit/a5c3e16be9b0c6566f554c574a527a48e07b50d4))
* **bankimport:** skip pending and zero-amount rows on CSV import ([#1055](https://github.com/hopps-app/hopps/issues/1055)) ([46084f6](https://github.com/hopps-app/hopps/commit/46084f6fb3a7dac17d2ef20cd3eaecb6edbfea02))
* **bommel:** reorder siblings by drag and drop ([#1048](https://github.com/hopps-app/hopps/issues/1048)) ([18b9f57](https://github.com/hopps-app/hopps/commit/18b9f573fa08b06539136d55520ab07a288507da))
* **categories:** complete lists, better search, rename, sort and add in place ([#1049](https://github.com/hopps-app/hopps/issues/1049)) ([e772384](https://github.com/hopps-app/hopps/commit/e7723846ba15e3c6d8ba14eea237a553da39304c))
* **retention:** configurable retention periods for activity and admin access logs ([#1023](https://github.com/hopps-app/hopps/issues/1023)) ([b60491a](https://github.com/hopps-app/hopps/commit/b60491af60dce8375ba75ac89a82ffe14a94edc7))


### Bug Fixes

* **transactions:** name the other side payer and payee instead of recipient and issuer ([#1050](https://github.com/hopps-app/hopps/issues/1050)) ([5699555](https://github.com/hopps-app/hopps/commit/56995559529105ad6b766236e501a800157a91f1))

## [3.3.0](https://github.com/hopps-app/hopps/compare/v3.2.0...v3.3.0) (2026-12-22)


### Features

* **admin:** Verbände als Plattform-Admin öffnen und verwalten ([#1020](https://github.com/hopps-app/hopps/issues/1020)) ([26e188a](https://github.com/hopps-app/hopps/commit/26e188a950857227717be6930f7db938ef143305))
* **auth:** Authentik accounts without admin rights, roles from Authentik groups ([#1044](https://github.com/hopps-app/hopps/issues/1044)) ([30ab6a4](https://github.com/hopps-app/hopps/commit/30ab6a435b0245e46bc27d333835176004de0c5b)), refs [#1039](https://github.com/hopps-app/hopps/issues/1039)


### Bug Fixes

* **docker:** current JDK base image for the backend services ([#1040](https://github.com/hopps-app/hopps/issues/1040)) ([98c44b1](https://github.com/hopps-app/hopps/commit/98c44b1657f11f4e75fef4c4657ae3c829f2f257))
* **keycloak-theme:** polish password update and 2FA setup pages ([#1021](https://github.com/hopps-app/hopps/issues/1021)) ([151e563](https://github.com/hopps-app/hopps/commit/151e563569b717c7fd8bc261da80af728dfa8a5e))

## [3.2.0](https://github.com/hopps-app/hopps/compare/v3.1.0...v3.2.0) (2026-12-11)


### Features

* **verband:** Kategoriegruppen als Verbands-Vorgabe importieren ([#1019](https://github.com/hopps-app/hopps/issues/1019)) ([4d8ebb9](https://github.com/hopps-app/hopps/commit/4d8ebb9f832372836e341fcfff31c726d9f2ceb2))


### Bug Fixes

* **az-document-ai:** use JDK HTTP client for Azure to stop Netty clash ([#1011](https://github.com/hopps-app/hopps/issues/1011)) ([97591b4](https://github.com/hopps-app/hopps/commit/97591b4d236a26314bd673ae4fbdd925f558a341))
* **frontend:** prepare types for TypeScript 6, i18next 27 and keycloak-js 26 ([#1010](https://github.com/hopps-app/hopps/issues/1010)) ([1ff272b](https://github.com/hopps-app/hopps/commit/1ff272b51bbc305349beaef2a0c4784ec915a680))

## [3.1.0](https://github.com/hopps-app/hopps/compare/v3.0.0...v3.1.0) (2026-12-07)


### Features

* **tenancy:** reserve the initial setup for a configured owner email ([#1003](https://github.com/hopps-app/hopps/issues/1003)) ([2721018](https://github.com/hopps-app/hopps/commit/2721018bf198c15dae501472cd42463c9889ffae))

## [3.0.0](https://github.com/hopps-app/hopps/compare/v2.6.0...v3.0.0) (2026-12-04)


### ⚠ BREAKING CHANGES

* **member:** hopps needs its own mailer (`QUARKUS_MAILER_*`, see `.env.example`). Notices to existing accounts go out through it; without it every invitation of an existing account ends as `INVITATION_FAILED`.

### Features

* **admin:** "Verein öffnen" in the admin portal ([e642054](https://github.com/hopps-app/hopps/commit/e642054c09dd6f09a0882931e390ce8237201117))
* **admin:** platform admins act in every organization as support ([2d66be1](https://github.com/hopps-app/hopps/commit/2d66be1cc7ba3e7b80eacae390ed52de33cbdcbc))
* **bankimport:** Pleo import with receipts as a new account type ([#989](https://github.com/hopps-app/hopps/issues/989)) ([8c30a8d](https://github.com/hopps-app/hopps/commit/8c30a8dd93edef1e1975dcab700315d31f64ff8c))
* **categories:** category presets for owners and associations ([#994](https://github.com/hopps-app/hopps/issues/994)) ([cce1025](https://github.com/hopps-app/hopps/commit/cce1025cba948cbdb2ebd4321a6f78ff55e49595))
* **keycloak:** emails from Keycloak in the hopps look ([#995](https://github.com/hopps-app/hopps/issues/995)) ([083fb4e](https://github.com/hopps-app/hopps/commit/083fb4efda918120ac52241db18b766cb71aecd0))
* **member:** invite existing accounts without revealing them, leave an organization ([#992](https://github.com/hopps-app/hopps/issues/992)) ([e94b1e2](https://github.com/hopps-app/hopps/commit/e94b1e25469a3581ded56af4a95dce002483bf8d))
* **org:** switch between several organizations, organization in the API path ([#991](https://github.com/hopps-app/hopps/issues/991)) ([9061a89](https://github.com/hopps-app/hopps/commit/9061a892d358dffa18f24df1b8f0424030a570eb))
* **roles:** roles and permissions ([#961](https://github.com/hopps-app/hopps/issues/961)) ([593b75e](https://github.com/hopps-app/hopps/commit/593b75ec23e95d5b218d3496ad12edbaf90179f8))
* **spa:** an account without an organization chooses before any form shows ([#997](https://github.com/hopps-app/hopps/issues/997)) ([b12ca3c](https://github.com/hopps-app/hopps/commit/b12ca3cb15fda57f1c82dabe5bc66f53ec3eca46))
* **spa:** support access banner and entry link for an organization ([f4a6be4](https://github.com/hopps-app/hopps/commit/f4a6be43519a4bde55ae2f6022fe7bfb71ac95d9))
* **verband:** associations with managers who administer every organization below ([#993](https://github.com/hopps-app/hopps/issues/993)) ([70be972](https://github.com/hopps-app/hopps/commit/70be9729cee489949257f2848507c103542513bb))


### Bug Fixes

* **dashboard:** first-steps strip readable in the dark theme ([#996](https://github.com/hopps-app/hopps/issues/996)) ([5fe98c8](https://github.com/hopps-app/hopps/commit/5fe98c86769c3a6bb203143451250ead8d2592b5))

## [2.6.0](https://github.com/hopps-app/hopps/compare/v2.5.1...v2.6.0) (2026-11-23)


### Features

* **bank-import:** add Commerzbank CSV template ([be8e082](https://github.com/hopps-app/hopps/commit/be8e0825e707fe4a57a4634b31d789e3779a549f))
* **bankimport:** import paypal activity exports ([eff945f](https://github.com/hopps-app/hopps/commit/eff945fb4dc2909753d51c36ae098659a8ccdaef))
* **registration:** ALTCHA spam protection, sign-up notifications and language switch ([#942](https://github.com/hopps-app/hopps/issues/942)) ([bfe38c6](https://github.com/hopps-app/hopps/commit/bfe38c6c71f36bd9c36a99509bf49cfa65bf4cbd))
* **transactions:** export all transactions as CSV ([1919a35](https://github.com/hopps-app/hopps/commit/1919a354b6fdc0ff48e3d78112d72813bd780247)), closes [#933](https://github.com/hopps-app/hopps/issues/933)


### Bug Fixes

* **admin:** sort vereine by last activity and use the spa buttons ([#937](https://github.com/hopps-app/hopps/issues/937)) ([8f38cf3](https://github.com/hopps-app/hopps/commit/8f38cf347f0013f2971946ab008ca1587c7ed69d))
* **i18n:** default app language to German ([#945](https://github.com/hopps-app/hopps/issues/945)) ([cc0f9eb](https://github.com/hopps-app/hopps/commit/cc0f9eb3d9ebe70e1ebc481dcabc61259772cb3e))

## [2.5.1](https://github.com/hopps-app/hopps/compare/v2.5.0...v2.5.1) (2026-11-16)


### Bug Fixes

* **receipts:** locale-format amount inputs in receipt review ([#952](https://github.com/hopps-app/hopps/issues/952)) ([6fcadd0](https://github.com/hopps-app/hopps/commit/6fcadd050e62823e9224415a11f0bd2c0c6f4191)), closes [#948](https://github.com/hopps-app/hopps/issues/948)

## [2.5.0](https://github.com/hopps-app/hopps/compare/v2.4.0...v2.5.0) (2026-11-13)


### Features

* **bommel:** rebuild the bommel screen with details panel, period filter and tour ([#917](https://github.com/hopps-app/hopps/issues/917)) ([d2df897](https://github.com/hopps-app/hopps/commit/d2df8977ca2c4a178a8c82eb8e1f6190a12abf89))
* **categories:** drag and drop import and room for many categories in the group dialog ([#931](https://github.com/hopps-app/hopps/issues/931)) ([805c7ff](https://github.com/hopps-app/hopps/commit/805c7ff43d03c4130907ba34f2e0a907000c611b))


### Bug Fixes

* **bommel:** calmer tour, sum arrow and centering polish ([#944](https://github.com/hopps-app/hopps/issues/944)) ([b7539b1](https://github.com/hopps-app/hopps/commit/b7539b1e389264ec34fd809325a2b9e9841d4f40))
* **upload-link:** polish the public upload page ([#914](https://github.com/hopps-app/hopps/issues/914)) ([d24b1d2](https://github.com/hopps-app/hopps/commit/d24b1d2510eb8db861fe829a83ed575f37e326df))


### Performance

* **transactions:** open the transaction drawer instantly and keep it in the url ([#930](https://github.com/hopps-app/hopps/issues/930)) ([828e653](https://github.com/hopps-app/hopps/commit/828e653ef22759c068afbd3033255b7f78557d0d))

## [2.4.0](https://github.com/hopps-app/hopps/compare/v2.3.1...v2.4.0) (2026-11-08)


### Features

* **categories:** two-level categories, hiding and export/import ([#913](https://github.com/hopps-app/hopps/issues/913)) ([184141d](https://github.com/hopps-app/hopps/commit/184141d0261547c26ebac1ab6fc672667238eb19))
* **self-hosting:** read passwords and keys from files ([#922](https://github.com/hopps-app/hopps/issues/922)) ([38be9f8](https://github.com/hopps-app/hopps/commit/38be9f8ceb07ed3b82aebe4af2acc3e98e81baaf))


### Bug Fixes

* **i18n:** spell NGO in uppercase ([#920](https://github.com/hopps-app/hopps/issues/920)) ([c5cea05](https://github.com/hopps-app/hopps/commit/c5cea0566bba3b70499d9437b2353b3024989258))
* **self-hosting:** initial setup with an existing account in single-tenant mode ([#923](https://github.com/hopps-app/hopps/issues/923)) ([d33f5fd](https://github.com/hopps-app/hopps/commit/d33f5fd14b2e7beb1c1084006c578b7a6c3f9dc1))
* **upload-links:** optional comment, clearer upload errors, drag and drop ([#919](https://github.com/hopps-app/hopps/issues/919)) ([47f102f](https://github.com/hopps-app/hopps/commit/47f102f39b5885f48d9f5e7f390cadcda0da429c))

## [2.3.1](https://github.com/hopps-app/hopps/compare/v2.3.0...v2.3.1) (2026-11-01)


### Bug Fixes

* **receipts:** next receipt after booking, lock confirmed transactions, regroup review form ([#908](https://github.com/hopps-app/hopps/issues/908)) ([25b9bb5](https://github.com/hopps-app/hopps/commit/25b9bb534c31d7095321cdd43af9bfdd56976fc4))

## [2.3.0](https://github.com/hopps-app/hopps/compare/v2.2.0...v2.3.0) (2026-11-01)


### Features

* **receipts:** split a receipt into several transactions ([#889](https://github.com/hopps-app/hopps/issues/889)) ([2521434](https://github.com/hopps-app/hopps/commit/25214341df45513f1586de3ca75ed0b6da239a64))


### Bug Fixes

* **bommel:** deleting a bommel keeps its transactions, receipts and bank accounts ([#892](https://github.com/hopps-app/hopps/issues/892)) ([f6c69d4](https://github.com/hopps-app/hopps/commit/f6c69d43d1a6c59f4fbbe251290b4af9c5fdd304))
* **receipts:** a split down to one part goes back to the single booking ([#890](https://github.com/hopps-app/hopps/issues/890)) ([8e0dde4](https://github.com/hopps-app/hopps/commit/8e0dde467947e5cb25f9d72193a6864f5e2bcc4d))
* **receipts:** split validation and receipts UI polish ([#891](https://github.com/hopps-app/hopps/issues/891)) ([d41bd44](https://github.com/hopps-app/hopps/commit/d41bd4495ca7b10a6de50dcccc668e26ec4e0d6f))

## [2.2.0](https://github.com/hopps-app/hopps/compare/v2.1.0...v2.2.0) (2026-10-27)


### Features

* first-use setup, category templates and unified empty and loading states ([#887](https://github.com/hopps-app/hopps/issues/887)) ([630fa5d](https://github.com/hopps-app/hopps/commit/630fa5d9a1a52762a7e23940656b2ee10ddb4b0d))

## [2.1.0](https://github.com/hopps-app/hopps/compare/v2.0.0...v2.1.0) (2026-10-21)


### Features

* **bankimport:** Volksbanken / Raiffeisenbanken Umsatz-CSV template ([#853](https://github.com/hopps-app/hopps/issues/853)) ([a81e621](https://github.com/hopps-app/hopps/commit/a81e62115c0aaa15d51da6f0cf0c5e942322d49e))
* CHF support for registration, bank accounts and import ([#852](https://github.com/hopps-app/hopps/issues/852)) ([504988c](https://github.com/hopps-app/hopps/commit/504988ccecf0396d57febf5623dd455f39da7972))
* **organization:** configurable currency (EUR/CHF), locked after first transaction ([#819](https://github.com/hopps-app/hopps/issues/819)) ([679645c](https://github.com/hopps-app/hopps/commit/679645c84ee3691cfdd41a00499b6a5630be8e28))


### Bug Fixes

* **frontend:** transactions start filter, CHF currency note, password comparison ([#870](https://github.com/hopps-app/hopps/issues/870)) ([43b3843](https://github.com/hopps-app/hopps/commit/43b3843b089e9e41b72a7344d359363c55388345))
* oidc scope default, upgrade notes workflow, compose image tags and org database ([#844](https://github.com/hopps-app/hopps/issues/844)) ([98c8cef](https://github.com/hopps-app/hopps/commit/98c8cefacc6f8db938a1d384704ad5cd233532da))

## [2.0.0](https://github.com/hopps-app/hopps/compare/v1.0.0...v2.0.0) (2026-09-30)


### ⚠ BREAKING CHANGES

* **auth:** VITE_KEYCLOAK_URL, VITE_KEYCLOAK_REALM and VITE_KEYCLOAK_CLIENT_ID are no longer read. Keycloak deployments set VITE_OIDC_PROVIDER_URL=<keycloak url>/realms/<realm> and VITE_OIDC_CLIENT_ID instead. The admin app is unchanged, see #838.
* **charts:** Das Chart bringt keine Datenbank mehr mit. Wer bisher auf das gebündelte Subchart gesetzt hat, muss PostgreSQL selbst bereitstellen und den org-Service über org.envVars/org.envFrom darauf zeigen (Beispiel in values.yaml).

### Bug Fixes

* **charts:** Chart.lock mit Chart.yaml synchronisieren ([#839](https://github.com/hopps-app/hopps/issues/839)) ([138a3cd](https://github.com/hopps-app/hopps/commit/138a3cd07e351544afc93c7c04f41c2334a8e475))


### Refactoring

* **auth:** Identity-Provisioning hinter eine Abstraktion legen, SPA-Login über oidc-client-ts ([#817](https://github.com/hopps-app/hopps/issues/817)) ([326c43f](https://github.com/hopps-app/hopps/commit/326c43f57c9e72be0cdac0b314d56e4e8b392e1d))
