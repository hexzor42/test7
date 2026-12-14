package com.messenger.app.ui.subscription

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.messenger.app.data.remote.ApiService
import com.messenger.app.ui.theme.CaduceiColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionScreen(api: ApiService, onBack: ()->Unit){
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var plans by remember{ mutableStateOf<List<Map<String,Any>>>(emptyList()) }
    var active by remember{ mutableStateOf<Map<String,Any>?>(null) }
    var selectedPlanId by remember{ mutableStateOf<Int?>(null) }
    var selectedMethod by remember{ mutableStateOf("mir") } // mir | crypto
    var selectedProvider by remember{ mutableStateOf("yookassa") }
    var providers by remember{ mutableStateOf<Map<String,Any>>(emptyMap()) }
    var loading by remember{ mutableStateOf(false) }

    suspend fun refresh(){
        try {
            plans = api.subscriptionPlans()
            val me = api.mySubscription()
            @Suppress("UNCHECKED_CAST") active = me["active"] as? Map<String,Any>
            try { providers = api.subscriptionProviders() } catch(e: Exception){}
        } catch(e: Exception){}
    }
    LaunchedEffect(Unit){ refresh() }

    Scaffold(topBar={
        TopAppBar(title={ Text("Caducei Premium ★") },
            navigationIcon={ IconButton(onClick=onBack){ Icon(Icons.Default.ArrowBack,null) } },
            colors=TopAppBarDefaults.topAppBarColors(containerColor=Color(0xFF1A1333), titleContentColor=Color.White, navigationIconContentColor=Color.White))
    }){ pad ->
        LazyColumn(modifier=Modifier.padding(pad).fillMaxSize().background(Color(0xFFF8F7FF)), contentPadding=PaddingValues(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp)){
            item{
                Card(colors=CardDefaults.cardColors(containerColor=Color.White), shape=RoundedCornerShape(18.dp), border=BorderStroke(1.dp, Color(0xFFE8E5FF))){
                    Column(Modifier.padding(16.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Surface(shape=CircleShape, color=CaduceiColors.Indigo, modifier=Modifier.size(44.dp)){ Box(contentAlignment=Alignment.Center){ Icon(Icons.Default.Star,null,tint=Color.White) } }
                            Spacer(Modifier.width(12.dp))
                            Column{
                                Text("Премиум, как в Telegram — только лучше", style=MaterialTheme.typography.titleMedium, fontWeight=FontWeight.Bold)
                                Text("Без рекламы • Больше файлов • Эксклюзивные эмодзи • Приоритет", style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        if(active!=null){
                            Card(colors=CardDefaults.cardColors(containerColor=Color(0xFFE9E6FF)), shape=RoundedCornerShape(12.dp)){
                                Row(Modifier.padding(12.dp), verticalAlignment=Alignment.CenterVertically){
                                    Icon(Icons.Default.Verified,null,tint=CaduceiColors.Indigo)
                                    Spacer(Modifier.width(8.dp))
                                    Column{ Text("У вас активен: ${active!!["plan_title"] ?: active!!["plan_code"]}", fontWeight=FontWeight.Bold, color=CaduceiColors.Indigo); Text("До: ${active!!["expires_at"]?.let{ java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.getDefault()).format(java.util.Date((it as Double).toLong())) } ?: "бессрочно"}", style=MaterialTheme.typography.bodySmall) }
                                }
                            }
                        } else {
                            Text("Оформи подписку и получи все плюсы сразу — оплата картой МИР или криптой (РФ-сервисы).", style=MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            // Планы
            items(plans, key={ (it["id"] as? Double)?.toInt() ?: it["id"].hashCode() }){ plan ->
                val id = (plan["id"] as? Double)?.toInt() ?: (plan["id"] as? Int ?: 0)
                val selected = selectedPlanId==id
                val title = plan["title"] as? String ?: ""
                val desc = plan["description"] as? String ?: ""
                val price = (plan["priceRub"] as? Double) ?: (plan["price_rub"] as? Double) ?: 0.0
                @Suppress("UNCHECKED_CAST") val feats = plan["features"] as? List<String> ?: emptyList()
                val interval = plan["interval"] as? String ?: "month"
                val perMonth = if(interval=="year") "≈199 ₽/мес" else if(interval=="lifetime") "навсегда" else "в месяц"
                Card(
                    onClick={ selectedPlanId=id },
                    colors=CardDefaults.cardColors(containerColor=if(selected) Color(0xFFE9E6FF) else Color.White),
                    shape=RoundedCornerShape(16.dp),
                    border=if(selected) BorderStroke(2.dp, CaduceiColors.Violet as Color) else BorderStroke(1.dp, Color(0xFFE8E5FF))
                ){
                    Column(Modifier.padding(16.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){
                                Text(title, style=MaterialTheme.typography.titleMedium, fontWeight=FontWeight.Bold, color=CaduceiColors.Indigo)
                                Text(desc, style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment=Alignment.End){
                                Text("${price.toInt()} ₽", style=MaterialTheme.typography.headlineSmall, fontWeight=FontWeight.Bold, color=CaduceiColors.Indigo)
                                Text(perMonth, style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        feats.forEach{ f ->
                            Row(verticalAlignment=Alignment.CenterVertically, modifier=Modifier.padding(vertical=2.dp)){
                                Icon(Icons.Default.CheckCircle,null, tint=CaduceiColors.Mint, modifier=Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp)); Text(f, style=MaterialTheme.typography.bodySmall)
                            }
                        }
                        if(id==2) { Spacer(Modifier.height(6.dp)); Surface(shape=RoundedCornerShape(8.dp), color=Color(0xFFFF5E78)){ Text("ВЫГОДНО -33%", color=Color.White, style=MaterialTheme.typography.labelSmall, modifier=Modifier.padding(6.dp,3.dp)) } }
                        if(id==4) { Spacer(Modifier.height(6.dp)); Surface(shape=RoundedCornerShape(8.dp), color=CaduceiColors.Violet){ Text("🔥 LIMITED", color=Color.White, style=MaterialTheme.typography.labelSmall, modifier=Modifier.padding(6.dp,3.dp)) } }
                    }
                }
            }
            // Выбор оплаты
            item{
                Card(colors=CardDefaults.cardColors(containerColor=Color.White), shape=RoundedCornerShape(16.dp)){
                    Column(Modifier.padding(16.dp)){
                        Text("Способ оплаты", style=MaterialTheme.typography.titleSmall, fontWeight=FontWeight.Bold)
                        Text("Как в Telegram Premium — но с картой МИР и криптой (РФ-сервисы)", style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            FilterChip(selected=selectedMethod=="mir", onClick={ selectedMethod="mir"; selectedProvider="yookassa" }, label={ Text("💳 Карта МИР") }, leadingIcon={ if(selectedMethod=="mir") Icon(Icons.Default.CheckCircle,null,modifier=Modifier.size(16.dp)) })
                            FilterChip(selected=selectedMethod=="crypto", onClick={ selectedMethod="crypto"; selectedProvider="cryptocloud" }, label={ Text("₿ Крипта") }, leadingIcon={ if(selectedMethod=="crypto") Icon(Icons.Default.CheckCircle,null,modifier=Modifier.size(16.dp)) })
                        }
                        Spacer(Modifier.height(10.dp))
                        if(selectedMethod=="mir"){
                            Text("Российские эквайринги — принимаются все карты МИР:", style=MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement=Arrangement.spacedBy(6.dp), modifier=Modifier.fillMaxWidth()){
                                listOf("yookassa" to "ЮKassa","cloudpayments" to "CloudPay","sber" to "Сбер","tinkoff" to "Тинькофф").forEach{ (code,label)->
                                    FilterChip(selected=selectedProvider==code, onClick={ selectedProvider=code }, label={ Text(label, style=MaterialTheme.typography.labelSmall) })
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("МИР — российская платёжная система. Принимаются МИР, МИР-Supreme, кобейдж. Без Visa/MC.", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text("Крипта — только через российские сервисы:", style=MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                listOf("cryptocloud" to "CryptoCloud","heleket" to "Heleket","aaio" to "AAIO","cryptobot" to "CryptoBot").forEach{ (code,label)->
                                    FilterChip(selected=selectedProvider==code, onClick={ selectedProvider=code }, label={ Text(label, style=MaterialTheme.typography.labelSmall) })
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick={
                                if(selectedPlanId==null){ Toast.makeText(ctx,"Выберите тариф",Toast.LENGTH_SHORT).show(); return@Button }
                                scope.launch{
                                    loading=true
                                    try{
                                        val plan = plans.firstOrNull{ ((it["id"] as? Double)?.toInt() ?: it["id"] as? Int) == selectedPlanId }
                                        val body = mutableMapOf<String,Any>("provider" to selectedProvider, "paymentMethod" to selectedMethod)
                                        if(plan!=null) body["planId"] = selectedPlanId!!
                                        val resp = api.subscribe(body)
                                        @Suppress("UNCHECKED_CAST") val pay = resp["payment"] as? Map<String,Any>
                                        val url = pay?.get("pay_url") as? String ?: (resp["subscription"] as? Map<*,*>)?.get("payUrl") as? String ?: ""
                                        Toast.makeText(ctx, "Инвойс создан: $url", Toast.LENGTH_LONG).show()
                                        // Авто-симуляция оплаты для демо (в проде — реальный webhook)
                                        val subId = ((resp["subscription"] as? Map<*,*>)?.get("id") as? Double)?.toInt() ?: 0
                                        if(subId!=0){
                                            try{ api.simulateSubscriptionPay(subId); Toast.makeText(ctx,"Оплата подтверждена — Premium активирован! ★",Toast.LENGTH_LONG).show(); refresh() } catch(e: Exception){}
                                        }
                                    } catch(e:Exception){ Toast.makeText(ctx, e.message ?: "Ошибка оплаты", Toast.LENGTH_LONG).show() }
                                    finally{ loading=false }
                                }
                            },
                            enabled=!loading && selectedPlanId!=null,
                            modifier=Modifier.fillMaxWidth(),
                            colors=ButtonDefaults.buttonColors(containerColor=CaduceiColors.Indigo)
                        ){ Text(if(loading) "Создаём счёт..." else "Оплатить ${if(selectedMethod=="mir") "картой МИР" else "криптой"} • ${plans.firstOrNull{ ((it["id"] as? Double)?.toInt() ?: it["id"] as? Int) == selectedPlanId }?.let{ (it["priceRub"] as? Double ?: it["price_rub"] as? Double ?: 0.0).toInt().toString() + " ₽" } ?: ""}") }
                        Text("Нажимая «Оплатить», вы соглашаетесь с офертой. Отмена в любой момент — доступ до конца периода.", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant, modifier=Modifier.padding(top=6.dp))
                    }
                }
            }
            item{
                Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF1A1333)), shape=RoundedCornerShape(16.dp)){
                    Column(Modifier.padding(16.dp)){
                        Text("Почему оплата только МИР и крипта?", style=MaterialTheme.typography.titleSmall, color=Color.White, fontWeight=FontWeight.Bold)
                        Text("Caducei — российский мессенджер. Visa/Mastercard/Stripe/PayPal не работают стабильно в РФ. Мы принимаем только МИР (ЮKassa, CloudPayments, Сбер, Тинькофф) и крипту через 5 РФ-сервисов — это надёжно и без блокировок. Как в Telegram Premium, только адаптировано для России.", style=MaterialTheme.typography.bodySmall, color=Color.White.copy(0.85f))
                    }
                }
            }
        }
    }
}
