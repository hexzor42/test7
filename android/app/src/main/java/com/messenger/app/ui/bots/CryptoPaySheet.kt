package com.messenger.app.ui.bots

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.ApiService
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CryptoPaySheet(api: ApiService, botId: Int? = null, chatId: Int? = null, onClose: ()->Unit = {}){
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var providers by remember{ mutableStateOf<List<Map<String,Any>>>(emptyList()) }
    var amount by remember{ mutableStateOf("100") }
    var currency by remember{ mutableStateOf("USDT") }
    var provider by remember{ mutableStateOf("cryptocloud") }
    var invoice by remember{ mutableStateOf<Map<String,Any>?>(null) }
    var expanded by remember{ mutableStateOf(false) }

    LaunchedEffect(Unit){
        try{ providers = api.cryptoProviders() } catch(e: Exception){}
        if(providers.isNotEmpty()) provider = providers.first()["code"] as? String ?: provider
    }

    Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer), modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(12.dp)){
            Row{ Icon(Icons.Default.AccountBalanceWallet, null); Spacer(Modifier.width(8.dp)); Text("Оплата криптой", style=MaterialTheme.typography.titleSmall) }
            Text("Только российские сервисы • Только крипта: CryptoCloud, Heleket, AAIO, CryptoBot, Lava.ru", style=MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value=amount, onValueChange={amount=it}, label={Text("Сумма ₽")}, singleLine=true, modifier=Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(value=currency, onValueChange={currency=it}, label={Text("Валюта")}, placeholder={Text("USDT/BTC/TON")}, singleLine=true, modifier=Modifier.weight(1f))
                // провайдер dropdown упрощено — текстовое поле
                OutlinedTextField(value=provider, onValueChange={provider=it}, label={Text("Провайдер")}, singleLine=true, modifier=Modifier.weight(1f))
            }
            if(providers.isNotEmpty()){
                Text("Доступно: " + providers.joinToString(", ") { (it["code"] as? String ?: "") }, style=MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick={
                scope.launch{
                    try{
                        val m = mutableMapOf<String,Any>("amountRub" to (amount.toDoubleOrNull() ?: 100.0), "currency" to currency, "provider" to provider)
                        if(botId!=null) m["botId"]=botId
                        if(chatId!=null) m["chatId"]=chatId
                        invoice = api.createCryptoInvoice(m)
                        Toast.makeText(ctx, "Инвойс создан ✓", Toast.LENGTH_SHORT).show()
                    } catch(e:Exception){ Toast.makeText(ctx, e.message ?: "Ошибка", Toast.LENGTH_LONG).show() }
                }
            }, modifier=Modifier.fillMaxWidth()){ Text("Создать крипто-инвойс") }

            if(invoice!=null){
                Spacer(Modifier.height(8.dp))
                Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
                    Column(Modifier.padding(10.dp)){
                        Text("Инвойс #${invoice!!["id"]} • ${invoice!!["provider"]} • ${invoice!!["status"]}", style=MaterialTheme.typography.labelMedium)
                        Text("₽${invoice!!["amount_rub"]} → ${invoice!!["amount_crypto"]} ${invoice!!["currency"]} (${invoice!!["network"]})", style=MaterialTheme.typography.bodySmall)
                        Text("Адрес: ${invoice!!["address"]}", style=MaterialTheme.typography.bodySmall)
                        val url = invoice!!["pay_url"] as? String ?: invoice!!["payUrl"] as? String
                        if(url!=null) Text("Pay URL: $url", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(6.dp))
                        Button(onClick={
                            scope.launch{
                                try{
                                    val id = (invoice!!["id"] as? Double)?.toInt() ?: (invoice!!["id"] as? Int ?: 0)
                                    val upd = api.simulateCryptoPay(id)
                                    invoice = upd
                                    Toast.makeText(ctx, "Оплачено (симуляция) ✓ tx=${upd["tx_hash"]}", Toast.LENGTH_SHORT).show()
                                } catch(e:Exception){ Toast.makeText(ctx, e.message ?: "Ошибка оплаты", Toast.LENGTH_SHORT).show() }
                            }
                        }){ Text("Симулировать оплату (тест)") }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            TextButton(onClick=onClose){ Text("Закрыть") }
            Text("Фиат/Stripe/PayPal исключены — только крипта через RU сервисы. Webhook: /api/crypto/webhook/:provider", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
