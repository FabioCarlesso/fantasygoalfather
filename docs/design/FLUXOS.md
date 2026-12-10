# Fluxos e mapa de telas

## Mapa de telas

```mermaid
flowchart TB
  Login --> Home
  Home --> Mercado & Escalacao[Escalação] & Liga & Parciais
  Mercado <--> Escalacao
  Liga --> TimeOutro[Time de outro participante]
  Liga --> Rankings[Rodada · Geral · Turno · Mata-mata]
  Home --> Perfil[Perfil / tema]
  Home -. ADMIN .-> Admin
  Admin --> Scouts[Lançar/corrigir scouts] & Rodada[Controle da rodada] & Participantes
```

## 1. Primeiro acesso

```mermaid
flowchart LR
  P[Admin cadastra o participante] --> A[Link de ativação no WhatsApp]
  A --> B[Criar senha]
  B --> C[Criar time: nome + escudo]
  A -->|link usado ou expirado| X[Tela: peça um novo link ao admin]
  C --> D[Tour rápido: 3 telas]
  D --> E[Escalação vazia com CTA 'Montar meu time']
```

## 2. Escalar (mercado aberto)

```mermaid
flowchart LR
  A[Escalação] --> B{Esquema}
  B --> C[Toque em slot vazio]
  C --> D[Mercado filtrado pela posição]
  D -->|+ atleta| A
  A --> E[Escolher capitão]
  E --> F[Salvar]
  F -->|ok| G[Toast 'Time salvo' + contagem regressiva]
  F -->|erro| H[Erro no slot ou no saldo]
  H --> A
```

Meta de usabilidade: time completo salvo em **menos de 2 min** no celular.

## 3. Acompanhar a rodada (mercado fechado)

```mermaid
flowchart LR
  A[Home: 'Rodada em andamento'] --> B[Parciais do meu time]
  B --> C[Toque no atleta: scouts]
  A --> D[Ranking parcial da liga]
  D --> E[Time de outro participante]
```

## 4. Fim da rodada

```mermaid
flowchart LR
  A[Rodada consolidada] --> B[Home: pontos finais, posição, variação de patrimônio]
  B --> C[Destaques: mito da rodada, maior pontuador]
  B --> D[Mercado reaberto]
```

## 5. Admin

```mermaid
flowchart LR
  A[Painel admin] --> B[Saúde: jobs, cota da API, erros]
  A --> C[Partida] --> D[Grade atletas × scouts] --> E[Salvar ajuste MANUAL] --> F[Reprocessar pontos]
  A --> G[Abrir/fechar mercado · marcar partida inválida · consolidar]
```
