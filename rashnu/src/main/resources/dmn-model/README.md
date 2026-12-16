# DMN Model — استانداردسازی محصولات کارت و نگاشت به جداول سوئیچ

این بسته مدل کامل سه‌لایهٔ استانداردسازی محصول کارت را نگه می‌دارد:
واژگان و مدل معنایی، منطق DMN/FEEL، و تعریف concrete محصول به‌همراه قرارداد نگاشت به جداول سوئیچ.

## نقش لایه‌ها

| لایه | نقش | خروجی |
|---|---|---|
| layer1 | واژگان SBVR، مدل معنایی محصول، حل وراثت، رجیستری کدها، اسکیماها، تایپ‌های DMN | پایهٔ معنایی و قراردادهای داده |
| layer2 | منطق مشترک (BKM) و تصمیم‌های DMN/FEEL | قواعد قابل تحلیل و اعتبارسنجی |
| layer3 | تعریف concrete محصول، قرارداد نگاشت، رجیستری‌ها و خروجی داده | ورودی مستقیم تولید SQL/بستهٔ داده |

## نقشهٔ فایل‌ها

```text
dmn-model/
├── README.md
├── STRUCTURE.md
├── layer1/
│   ├── vocabulary/sbvr_glossary.yaml
│   ├── model/product_semantic_model.yaml
│   ├── model/inheritance_resolution_rules.yaml
│   ├── registries/code_registry.yaml
│   ├── schemas/product.schema.json
│   ├── schemas/limit_rule.schema.json
│   ├── schemas/transaction_context.schema.json
│   └── dmn/00_common_types.dmn
├── layer2/
│   └── dmn/
│       ├── 05_shared_bkm.dmn
│       ├── 10_profile_check.dmn
│       ├── 20_lifecycle_decision.dmn
│       ├── 30_eligibility_decision.dmn
│       ├── 40_authorization_matrix.dmn
│       ├── 50_limit_precedence.dmn
│       ├── 60_limit_evaluation.dmn
│       ├── 70_regulatory_check.dmn
│       ├── 80_cross_constraint_validation.dmn
│       └── 90_decision_service.dmn
└── layer3/
    └── products/
        ├── 100/product-100.yaml
        └── 140/
            ├── product-140.yaml
            ├── mapping_contract.yaml
            ├── limit_registry.yaml
            ├── remediation_decisions.yaml
            ├── slot_registry.yaml
            ├── resolved/product-140.resolved.yaml
            └── generated/param_limit_140.csv
