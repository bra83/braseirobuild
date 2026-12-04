# Contrato adicional ECO–Divã: materiais educacionais v1

**Estado:** novo contrato do receptor ECO; ainda não é formato confirmado do exportador Divã 14.1.0. O ZIP foi localizado na biblioteca, mas a materialização dos bytes foi negada. Não alterar o contrato existente `do-zero-ao-diva.educacional.v1` dos cartões.

O exportador deverá projetar somente conteúdo editorial publicado, sem notas, respostas pessoais, progresso, prontuários, dados de pacientes, credenciais ou histórico de simulação. Não exportar registros pessoais nem texto de consultas reais. IDs estáveis do conteúdo editorial. Casos, oficinas, laboratórios, exercícios e avaliações devem ser projetados como seções tituladas, preservando o conteúdo original e referências; nenhuma alteração de autoria. O produtor é responsável por verificar ausência de dados privados inclusive dentro de texto livre.

Exemplo fictício:

```json
{
  "schema": "do-zero-ao-diva.material.v1",
  "purpose": "estudo teórico",
  "material": {
    "id": "CASO-01",
    "kind": "caso",
    "title": "Exemplo fictício",
    "sections": [
      {
        "title": "Vinheta",
        "text": "Situação fictícia."
      },
      {
        "title": "Discussão",
        "text": "Perguntas de estudo."
      }
    ]
  },
  "references": [],
  "review": null
}
```

Tipos: caso, oficina, laboratorio, exercicio, avaliacao. Cada ID é estável por tipo, 1–80 caracteres ASCII alfanuméricos, ponto, hífen e sublinhado; primeiro alfanumérico. Título 1–160 caracteres. 1–60 seções, título 1–160, texto 1–20.000. Referências e review seguem o mesmo esquema validado de cartões v1. Limite 250.000 caracteres por JSON, 100.000 no texto convertido, 240 arquivos ou 8.000.000 caracteres totais por lote. Sem campos extras. A mesma seleção pode combinar formatos. Tudo validado antes de persistir. Registros existentes preservados em falha. O material não alimenta pesquisa neural clínica; o bloqueio utiliza o prefixo de ID e a marca studyOnly. Nenhum progresso pessoal é importado/exportado.

Critérios restantes: implementar projeção no exportador real, executar contratos reais dos dois lados, confirmar intercâmbio Android físico. A integração completa não é certificada por este contrato.
