# Stripe Configuration Checklist For Errly

Este documento descreve o que ainda falta configurar fora do código para colocar a integração do Stripe em funcionamento no Errly.

Ordem recomendada:

1. configurar e validar primeiro no sandbox
2. repetir a configuração equivalente em produção

## O que o código já espera

O backend já está preparado para estes fluxos:

- `/upgrade` mostra upgrade apenas para contas `FREE`
- `/upgrade/checkout` cria a sessão de checkout hospedada no Stripe
- `/billing/stripe/webhook` recebe eventos de assinatura
- `/account/billing` abre o Customer Portal para contas já vinculadas ao Stripe
- contas `PRO` sem vínculo Stripe não quebram a UI e ficam sinalizadas como pendentes de vínculo

Para o fluxo ficar operacional, ainda faltam as configurações abaixo.

## Parte 1: configurar primeiro no Stripe sandbox

### 1. Criar ou acessar a conta Stripe de teste

- entrar no Dashboard do Stripe
- ativar `Sandbox` ou `test mode`

Referências:

- https://docs.stripe.com/get-started
- https://docs.stripe.com/test-mode

### 2. Criar o produto do plano

- abrir `Product catalog` ou `Products`
- criar um produto chamado `Errly Pro`

### 3. Criar o preço recorrente

- adicionar um `Price` recorrente ao produto
- escolher valor, moeda e periodicidade
- copiar o `Price ID` no formato `price_...`

Esse valor entra em:

```env
ERRLY_STRIPE_PRO_PRICE_ID=price_xxx
```

### 4. Copiar a secret key de teste

- abrir `Developers` > `API keys`
- copiar a `Secret key` de teste no formato `sk_test_...`

Esse valor entra em:

```env
ERRLY_STRIPE_SECRET_KEY=sk_test_xxx
```

### 5. Ativar o Customer Portal

- abrir `Customer portal`
- ativar o portal
- garantir pelo menos:
  - `Payment methods`
  - `Invoice history`
  - `Cancel subscription`, se quiser autoatendimento de cancelamento
- definir a URL de retorno para o Errly

Valor recomendado no Errly:

```env
ERRLY_STRIPE_CUSTOMER_PORTAL_RETURN_URL=http://localhost:8080/account/settings
```

Referências:

- https://docs.stripe.com/customer-management
- https://docs.stripe.com/customer-management/configure-portal

### 6. Criar o webhook de sandbox

- abrir `Workbench` > `Webhooks`
- criar um novo destination do tipo `Webhook`
- usar a URL pública do backend local apontando para:

```text
/billing/stripe/webhook
```

Exemplo:

```text
https://SEU-TUNEL.ngrok-free.app/billing/stripe/webhook
```

- selecionar estes eventos:
  - `customer.subscription.created`
  - `customer.subscription.updated`
  - `customer.subscription.deleted`
- copiar o `Signing secret` no formato `whsec_...`

Esse valor entra em:

```env
ERRLY_STRIPE_WEBHOOK_SECRET=whsec_xxx
```

Referência:

- https://docs.stripe.com/workbench/webhooks

### 7. Expor o backend local para o webhook

Se estiver testando localmente, o Stripe precisa de uma URL pública.

Pode usar:

- `ngrok`
- `cloudflared`

### 8. Configurar as variáveis de ambiente do backend

Configuração mínima para sandbox:

```env
ERRLY_STRIPE_ENABLED=true
ERRLY_STRIPE_SECRET_KEY=sk_test_xxx
ERRLY_STRIPE_WEBHOOK_SECRET=whsec_xxx
ERRLY_STRIPE_PRO_PRICE_ID=price_xxx
APP_BASE_URL=http://localhost:8080
```

Opcionalmente, deixar explícito:

```env
ERRLY_STRIPE_CHECKOUT_SUCCESS_URL=http://localhost:8080/upgrade?checkout=success
ERRLY_STRIPE_CHECKOUT_CANCEL_URL=http://localhost:8080/upgrade?checkout=cancelled
ERRLY_STRIPE_CUSTOMER_PORTAL_RETURN_URL=http://localhost:8080/account/settings
```

### 9. Validar o fluxo real em sandbox

- subir o backend com as variáveis acima
- abrir `/upgrade`
- iniciar o checkout em uma conta `FREE`
- concluir o pagamento com cartão de teste
- confirmar que o Stripe enviou o webhook
- confirmar que a assinatura local foi sincronizada para `PRO`
- abrir `/account/settings`
- validar que `Manage billing` aparece
- abrir `/account/billing`
- confirmar que o Customer Portal abre corretamente

Cartão de teste comum:

- `4242 4242 4242 4242`
- data futura qualquer
- CVC qualquer

Referência:

- https://docs.stripe.com/testing

## Parte 2: depois configurar em produção

Só faça esta parte depois de o sandbox estar validado ponta a ponta.

### 1. Repetir o produto e o preço em modo live

- trocar o Dashboard para modo live
- criar ou revisar o produto `Errly Pro`
- criar o `Price` live equivalente
- copiar o `Price ID` live

Importante:

- `price_...` de sandbox e de produção são diferentes
- nunca reutilizar IDs de teste em produção

### 2. Copiar a secret key live

- abrir `Developers` > `API keys`
- copiar a `Secret key` live no formato `sk_live_...`

### 3. Configurar o Customer Portal live

- ativar o portal no ambiente live
- revisar métodos de pagamento, invoices e cancelamento
- definir a URL de retorno com o domínio real do Errly

Exemplo:

```env
ERRLY_STRIPE_CUSTOMER_PORTAL_RETURN_URL=https://SEU-DOMINIO/account/settings
```

### 4. Criar o webhook live

- criar um destination live para:

```text
https://SEU-DOMINIO/billing/stripe/webhook
```

- selecionar os mesmos eventos:
  - `customer.subscription.created`
  - `customer.subscription.updated`
  - `customer.subscription.deleted`
- copiar o `Signing secret` live

### 5. Configurar as variáveis live no ambiente de produção

Configuração mínima:

```env
ERRLY_STRIPE_ENABLED=true
ERRLY_STRIPE_SECRET_KEY=sk_live_xxx
ERRLY_STRIPE_WEBHOOK_SECRET=whsec_live_xxx
ERRLY_STRIPE_PRO_PRICE_ID=price_live_xxx
APP_BASE_URL=https://SEU-DOMINIO
```

Se quiser explicitar:

```env
ERRLY_STRIPE_CHECKOUT_SUCCESS_URL=https://SEU-DOMINIO/upgrade?checkout=success
ERRLY_STRIPE_CHECKOUT_CANCEL_URL=https://SEU-DOMINIO/upgrade?checkout=cancelled
ERRLY_STRIPE_CUSTOMER_PORTAL_RETURN_URL=https://SEU-DOMINIO/account/settings
```

### 6. Validar antes de liberar para usuários

- executar uma compra real controlada, com baixo risco
- verificar recebimento do webhook no ambiente produtivo
- confirmar sincronização da assinatura local
- validar abertura do Customer Portal
- validar cancelamento, renovação e atualização de status

## Checklist final

Antes de considerar a integração operacional, confirme:

- existe `Price ID` correto para sandbox
- existe `Price ID` correto para produção
- as `Secret keys` estão corretas por ambiente
- os `Webhook secrets` estão corretos por ambiente
- o `APP_BASE_URL` está correto em cada ambiente
- o endpoint `/billing/stripe/webhook` está acessível publicamente no ambiente em uso
- um checkout de sandbox foi concluído com webhook processado
- o Customer Portal foi aberto com sucesso a partir do Errly
