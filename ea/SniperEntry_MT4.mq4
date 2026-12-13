//+------------------------------------------------------------------+
//|                                              SniperEntry_MT4.mq4 |
//|                        Universal MT4 Auto-Trading Bridge EA      |
//|         Supports ANY MT4 Broker (Demo & Real), SL/Trailing/BE    |
//+------------------------------------------------------------------+
#property copyright "Sniper Entry Platform"
#property version   "1.00"
#property strict

//--- Connection Settings (match your Sniper Entry Android app)
input string InpBridgeBaseUrl    = "https://us-central1-gen-lang-client-0405371355.cloudfunctions.net/eaBridge";
input string InpUserId           = "";          // Firebase UID shown in Sniper Entry app
input string InpAccountId        = "";          // Account ID shown in Sniper Entry app
input string InpEaToken          = "";          // Secret Pairing Token (shown once on connect)
input int    InpPollSeconds      = 3;           // Heartbeat & Signal poll interval (sec)
input int    InpMagicNumber      = 261212;      // Unique EA Magic Number
input int    InpSlippagePoints   = 30;          // Max slippage in points

//--- Fallback Local Defaults & Direct Signal Flow (works even in No-Login Mode)
input bool            InpAllowAutoTrade     = true;       // Master local safety switch
input bool            InpDirectSignalFlow   = true;       // Trade live chart signals directly when Cloud UID/Token blank
input bool            InpRequireAllFourTf   = true;       // Entry must confirm 1m, 5m, 15m, and 1h all agree
input bool            InpConfirmRealDirect  = false;      // Must be true to auto-trade REAL account in No-Login Mode
input ENUM_TIMEFRAMES InpSignalTimeframe    = PERIOD_M15; // Fallback single timeframe when 4-TF check disabled
input double          InpDefaultLots        = 0.01;
input int             InpDefaultMaxOpen     = 2;
input double          InpDefaultSlPips      = 30.0;
input double          InpDefaultTpPips      = 60.0;
input bool            InpRequireStopLoss    = true;

//--- Runtime State
datetime g_lastPollTime          = 0;
datetime g_lastSuccessTime       = 0;
int      g_consecutiveFailures   = 0;
string   g_lastError             = "";
string   g_dayKey                = "";
double   g_dayStartEquity        = 0.0;
double   g_peakEquity            = 0.0;

//--- Cloud-Synced Config State
bool     g_cloudAutoEnabled      = false;
string   g_requestedMode         = "DEMO";
bool     g_realModeConfirmed     = false;
bool     g_riskLimitHalted       = false;
double   g_cfgLots               = 0.01;
int      g_cfgMaxPositions       = 2;
string   g_cfgSlMode             = "PIPS";
double   g_cfgSlPips             = 30.0;
double   g_cfgSlPriceDist        = 5.0;
double   g_cfgTpPips             = 60.0;
bool     g_cfgRequireSl          = true;
bool     g_cfgTrailingEnabled    = true;
double   g_cfgTrailActPips       = 15.0;
double   g_cfgTrailDistPips      = 12.0;
double   g_cfgTrailStepPips      = 3.0;
bool     g_cfgBeEnabled          = true;
double   g_cfgBeTriggerPips      = 12.0;
double   g_cfgBeLockPips         = 2.0;
bool     g_cfgProfitLockEnabled  = true;
double   g_cfgProfitLockUsd      = 25.0;
double   g_cfgProfitLockPct      = 50.0;
bool     g_cfgPartialEnabled     = false;
double   g_cfgPartialTriggerPips = 25.0;
double   g_cfgPartialPct         = 50.0;
double   g_cfgMaxDailyLossPct    = 3.0;
double   g_cfgMaxDrawdownPct     = 10.0;

string   g_lastSignalAction      = "WAIT_4TF";
double   g_lastSignalScore       = 0.0;
string   g_tfM1Status            = "WAIT";
string   g_tfM5Status            = "WAIT";
string   g_tfM15Status           = "WAIT";
string   g_tfH1Status            = "WAIT";
string   g_executedFile          = "SniperEntry_MT4_ExecutedSignals.txt";

bool IsCloudPaired()
{
   return (StringLen(InpUserId) > 0 && StringLen(InpAccountId) > 0 && StringLen(InpEaToken) > 0);
}

//+------------------------------------------------------------------+
//| Expert initialization function                                   |
//+------------------------------------------------------------------+
int OnInit()
{
   if(!IsCloudPaired())
   {
      if(InpDirectSignalFlow)
         Print("[SniperEntry MT4] No-Login Direct Signal Flow Mode active on ", _Symbol);
      else
         Print("[SniperEntry MT4] Configure InpUserId, InpAccountId, and InpEaToken from the app.");
   }
   g_cfgLots         = InpDefaultLots;
   g_cfgMaxPositions = MathMax(1, InpDefaultMaxOpen);
   g_cfgSlPips       = InpDefaultSlPips;
   g_cfgTpPips       = InpDefaultTpPips;
   g_cfgRequireSl    = InpRequireStopLoss;
   if(!IsCloudPaired() && InpDirectSignalFlow)
   {
      g_cloudAutoEnabled  = InpAllowAutoTrade;
      g_requestedMode     = IsDemo() ? "DEMO" : (InpConfirmRealDirect ? "REAL" : "DEMO");
      g_realModeConfirmed = InpConfirmRealDirect;
   }
   g_peakEquity  = MathMax(AccountEquity(), AccountBalance());
   UpdateDailyEquityAnchor();
   EventSetTimer(1);
   SyncWithCloud();
   EvaluateDirectSignalFlow();
   return(INIT_SUCCEEDED);
}

void OnDeinit(const int reason)
{
   EventKillTimer();
   Comment("");
}

void OnTick()
{
   ManageOpenPositions();
   EvaluateDirectSignalFlow();
}

void OnTimer()
{
   ManageOpenPositions();
   int backoff = (g_consecutiveFailures > 0) ? MathMin(60, InpPollSeconds * (int)MathPow(2, MathMin(g_consecutiveFailures, 4))) : InpPollSeconds;
   if(TimeCurrent() - g_lastPollTime >= backoff)
   {
      SyncWithCloud();
      EvaluateDirectSignalFlow();
   }
   RenderChartHud();
}

//+------------------------------------------------------------------+
//| Daily & Peak Equity Risk Tracking                                |
//+------------------------------------------------------------------+
void UpdateDailyEquityAnchor()
{
   MqlDateTime dt;
   TimeToStruct(TimeGMT(), dt);
   string today = StringFormat("%04d-%02d-%02d", dt.year, dt.mon, dt.day);
   if(today != g_dayKey)
   {
      g_dayKey = today;
      g_dayStartEquity = MathMax(AccountEquity(), AccountBalance());
   }
   if(AccountEquity() > g_peakEquity) g_peakEquity = AccountEquity();
}

bool CheckRiskGuards(string &outReason)
{
   UpdateDailyEquityAnchor();
   double eq = AccountEquity();
   if(g_dayStartEquity > 0.0)
   {
      double dailyLossPct = ((g_dayStartEquity - eq) / g_dayStartEquity) * 100.0;
      if(dailyLossPct >= g_cfgMaxDailyLossPct)
      {
         outReason = StringFormat("Max daily loss reached (%.2f%% >= %.2f%%)", dailyLossPct, g_cfgMaxDailyLossPct);
         return false;
      }
   }
   if(g_peakEquity > 0.0)
   {
      double ddPct = ((g_peakEquity - eq) / g_peakEquity) * 100.0;
      if(ddPct >= g_cfgMaxDrawdownPct)
      {
         outReason = StringFormat("Max account drawdown reached (%.2f%% >= %.2f%%)", ddPct, g_cfgMaxDrawdownPct);
         return false;
      }
   }
   if(g_riskLimitHalted)
   {
      outReason = "Risk limit halted in cloud settings";
      return false;
   }
   return true;
}

//+------------------------------------------------------------------+
//| Universal Broker Symbol & Pip Helpers                            |
//+------------------------------------------------------------------+
string ResolveBrokerSymbol(string hint)
{
   if(SymbolSelect(hint, true)) return hint;
   string upperHint = hint;
   StringToUpper(upperHint);

   string aliases[];
   if(StringFind(upperHint, "XAU") >= 0 || StringFind(upperHint, "GOLD") >= 0)
   {
      ArrayResize(aliases, 4);
      aliases[0] = "XAUUSD"; aliases[1] = "GOLD"; aliases[2] = "XAU/USD"; aliases[3] = "XAUUSD.";
   }
   else if(StringFind(upperHint, "BTC") >= 0)
   {
      ArrayResize(aliases, 3);
      aliases[0] = "BTCUSD"; aliases[1] = "BTC/USD"; aliases[2] = "BTCUSDT";
   }
   else if(StringFind(upperHint, "GBPUSD") >= 0 || StringFind(upperHint, "GBP/USD") >= 0)
   {
      ArrayResize(aliases, 4);
      aliases[0] = "GBPUSD"; aliases[1] = "GBP/USD"; aliases[2] = "GBPUSD."; aliases[3] = "GBPUSDM";
   }
   else if(StringFind(upperHint, "GBPJPY") >= 0 || StringFind(upperHint, "GBP/JPY") >= 0)
   {
      ArrayResize(aliases, 4);
      aliases[0] = "GBPJPY"; aliases[1] = "GBP/JPY"; aliases[2] = "GBPJPY."; aliases[3] = "GBPJPYM";
   }
   else if(StringFind(upperHint, "EURUSD") >= 0 || StringFind(upperHint, "EUR/USD") >= 0)
   {
      ArrayResize(aliases, 4);
      aliases[0] = "EURUSD"; aliases[1] = "EUR/USD"; aliases[2] = "EURUSD."; aliases[3] = "EURUSDM";
   }
   else
   {
      ArrayResize(aliases, 1);
      aliases[0] = upperHint;
   }

   int total = SymbolsTotal(false);
   for(int i = 0; i < total; i++)
   {
      string sym = SymbolName(i, false);
      string symUpper = sym;
      StringToUpper(symUpper);
      for(int a = 0; a < ArraySize(aliases); a++)
      {
         if(StringFind(symUpper, aliases[a]) == 0 || StringFind(symUpper, aliases[a]) >= 0)
         {
            if(SymbolSelect(sym, true)) return sym;
         }
      }
   }
   return Symbol();
}

double GetPipSize(string sym)
{
   double pt = MarketInfo(sym, MODE_POINT);
   int digits = (int)MarketInfo(sym, MODE_DIGITS);
   if(digits == 3 || digits == 5) return pt * 10.0;
   if(digits == 2 && (StringFind(sym, "XAU") >= 0 || StringFind(sym, "GOLD") >= 0 || StringFind(sym, "BTC") >= 0))
      return 0.10;
   return pt;
}

double NormalizeLots(string sym, double lots)
{
   double minLot  = MarketInfo(sym, MODE_MINLOT);
   double maxLot  = MarketInfo(sym, MODE_MAXLOT);
   double lotStep = MarketInfo(sym, MODE_LOTSTEP);
   if(lotStep <= 0.0) lotStep = 0.01;
   double stepped = MathFloor(lots / lotStep + 1e-9) * lotStep;
   if(stepped < minLot) stepped = minLot;
   if(stepped > maxLot) stepped = maxLot;
   return NormalizeDouble(stepped, 2);
}

int CountEaOpenPositions()
{
   int count = 0;
   for(int i = OrdersTotal() - 1; i >= 0; i--)
   {
      if(!OrderSelect(i, SELECT_BY_POS, MODE_TRADES)) continue;
      if(OrderMagicNumber() == InpMagicNumber && (OrderType() == OP_BUY || OrderType() == OP_SELL))
         count++;
   }
   return count;
}

//+------------------------------------------------------------------+
//| Duplicate Signal Prevention                                      |
//+------------------------------------------------------------------+
bool IsSignalAlreadyExecuted(string signalId)
{
   if(StringLen(signalId) == 0) return true;
   if(GlobalVariableCheck("SE_SIG_" + signalId)) return true;

   string commentTag = "SE:" + StringSubstr(signalId, 0, 24);
   for(int i = OrdersTotal() - 1; i >= 0; i--)
   {
      if(OrderSelect(i, SELECT_BY_POS, MODE_TRADES) && OrderComment() == commentTag) return true;
   }
   for(int h = OrdersHistoryTotal() - 1; h >= MathMax(0, OrdersHistoryTotal() - 150); h--)
   {
      if(OrderSelect(h, SELECT_BY_POS, MODE_HISTORY) && OrderComment() == commentTag) return true;
   }

   int fh = FileOpen(g_executedFile, FILE_READ | FILE_TXT);
   if(fh != INVALID_HANDLE)
   {
      while(!FileIsEnding(fh))
      {
         if(FileReadString(fh) == signalId) { FileClose(fh); return true; }
      }
      FileClose(fh);
   }
   return false;
}

void MarkSignalExecuted(string signalId)
{
   GlobalVariableSet("SE_SIG_" + signalId, (double)TimeCurrent());
   int fh = FileOpen(g_executedFile, FILE_READ | FILE_WRITE | FILE_TXT);
   if(fh != INVALID_HANDLE)
   {
      FileSeek(fh, 0, SEEK_END);
      FileWriteString(fh, signalId + "\n");
      FileClose(fh);
   }
}

//+------------------------------------------------------------------+
//| Advanced Stop Loss, Trailing Stop, Break-Even, Profit Lock       |
//+------------------------------------------------------------------+
void ManageOpenPositions()
{
   for(int i = OrdersTotal() - 1; i >= 0; i--)
   {
      if(!OrderSelect(i, SELECT_BY_POS, MODE_TRADES)) continue;
      if(OrderMagicNumber() != InpMagicNumber) continue;
      int type = OrderType();
      if(type != OP_BUY && type != OP_SELL) continue;

      string sym     = OrderSymbol();
      int digits     = (int)MarketInfo(sym, MODE_DIGITS);
      double pt      = MarketInfo(sym, MODE_POINT);
      double pip     = GetPipSize(sym);
      double bid     = MarketInfo(sym, MODE_BID);
      double ask     = MarketInfo(sym, MODE_ASK);
      double minStop = MarketInfo(sym, MODE_STOPLEVEL) * pt;
      double openPx  = OrderOpenPrice();
      double curSl   = OrderStopLoss();
      double curTp   = OrderTakeProfit();
      double curPx   = (type == OP_BUY) ? bid : ask;
      double profitPips = (type == OP_BUY) ? (curPx - openPx) / pip : (openPx - curPx) / pip;

      // 1. Optional Partial Profit Closing (once per ticket)
      string partialKey = "SE_PARTIAL_" + IntegerToString(OrderTicket());
      if(g_cfgPartialEnabled && !GlobalVariableCheck(partialKey) && profitPips >= g_cfgPartialTriggerPips)
      {
         double closeLots = NormalizeLots(sym, OrderLots() * (g_cfgPartialPct / 100.0));
         if(closeLots >= MarketInfo(sym, MODE_MINLOT) && closeLots < OrderLots())
         {
            if(OrderClose(OrderTicket(), closeLots, curPx, InpSlippagePoints, clrGold))
            {
               GlobalVariableSet(partialKey, 1.0);
               continue; // Order ticket may change after partial close
            }
         }
      }

      double candidateSl = curSl;

      // 2. Break-Even Protection (only moves SL in profitable direction)
      if(g_cfgBeEnabled && profitPips >= g_cfgBeTriggerPips)
      {
         double beSl = (type == OP_BUY)
            ? NormalizeDouble(openPx + g_cfgBeLockPips * pip, digits)
            : NormalizeDouble(openPx - g_cfgBeLockPips * pip, digits);
         if(type == OP_BUY && (candidateSl <= 0.0 || beSl > candidateSl)) candidateSl = beSl;
         if(type == OP_SELL && (candidateSl <= 0.0 || beSl < candidateSl)) candidateSl = beSl;
      }

      // 3. Automatic Profit Locking in USD
      if(g_cfgProfitLockEnabled && OrderProfit() >= g_cfgProfitLockUsd && OrderProfit() > 0.0)
      {
         double lockRatio = MathMin(90.0, MathMax(10.0, g_cfgProfitLockPct)) / 100.0;
         double lockDist  = MathAbs(curPx - openPx) * lockRatio;
         double lockSl    = (type == OP_BUY)
            ? NormalizeDouble(openPx + lockDist, digits)
            : NormalizeDouble(openPx - lockDist, digits);
         if(type == OP_BUY && (candidateSl <= 0.0 || lockSl > candidateSl)) candidateSl = lockSl;
         if(type == OP_SELL && (candidateSl <= 0.0 || lockSl < candidateSl)) candidateSl = lockSl;
      }

      // 4. Trailing Stop (never moves backwards, never removes existing SL)
      if(g_cfgTrailingEnabled && profitPips >= g_cfgTrailActPips)
      {
         double trailSl = (type == OP_BUY)
            ? NormalizeDouble(curPx - g_cfgTrailDistPips * pip, digits)
            : NormalizeDouble(curPx + g_cfgTrailDistPips * pip, digits);

         if(type == OP_BUY)
         {
            double stepReq = (curSl > 0.0) ? (curSl + g_cfgTrailStepPips * pip) : 0.0;
            if(trailSl > candidateSl && trailSl >= stepReq) candidateSl = trailSl;
         }
         else
         {
            double stepReq = (curSl > 0.0) ? (curSl - g_cfgTrailStepPips * pip) : 1e12;
            if((candidateSl <= 0.0 || trailSl < candidateSl) && trailSl <= stepReq) candidateSl = trailSl;
         }
      }

      // Enforce strict forward-only SL & broker StopLevel safety
      if(candidateSl > 0.0)
      {
         if(type == OP_BUY)
         {
            if(curSl > 0.0 && candidateSl <= curSl + pt) continue; // Never move backwards or remove SL
            if(bid - candidateSl < minStop) continue;
         }
         else
         {
            if(curSl > 0.0 && candidateSl >= curSl - pt) continue; // Never move backwards or remove SL
            if(candidateSl - ask < minStop) continue;
         }
         if(!OrderModify(OrderTicket(), openPx, candidateSl, curTp, 0, clrAqua))
         {
            g_lastError = "Modify SL failed #" + IntegerToString(GetLastError());
         }
      }
   }
}

void CloseAllPositions(string reason)
{
   for(int i = OrdersTotal() - 1; i >= 0; i--)
   {
      if(!OrderSelect(i, SELECT_BY_POS, MODE_TRADES)) continue;
      if(OrderMagicNumber() != InpMagicNumber) continue;
      int type = OrderType();
      if(type != OP_BUY && type != OP_SELL) continue;
      double px = (type == OP_BUY) ? MarketInfo(OrderSymbol(), MODE_BID) : MarketInfo(OrderSymbol(), MODE_ASK);
      if(!OrderClose(OrderTicket(), OrderLots(), px, InpSlippagePoints, clrRed))
      {
         Print("[SniperEntry MT4] CloseAll failed ticket=", OrderTicket(), " err=", GetLastError());
      }
   }
   Print("[SniperEntry MT4] Emergency Close-All executed: ", reason);
}

//+------------------------------------------------------------------+
//| Execute Incoming Signal with Mandatory SL Protection             |
//+------------------------------------------------------------------+
void ExecuteCloudSignal(string sigId, string dir, string symbolHint, double suggestedSl, double suggestedTp)
{
   if(IsSignalAlreadyExecuted(sigId))
   {
      SendExecutionAck(sigId, "0", symbolHint, dir, g_cfgLots, 0, 0, 0, 0, "DUPLICATE_SKIPPED", "Already executed");
      return;
   }

   if(!InpAllowAutoTrade || !g_cloudAutoEnabled || !IsTradeAllowed())
   {
      SendExecutionAck(sigId, "0", symbolHint, dir, g_cfgLots, 0, 0, 0, 0, "RISK_BLOCKED", "Auto trading disabled or terminal trading locked");
      return;
   }

   string detectedMode = IsDemo() ? "DEMO" : "REAL";
   if(g_requestedMode != detectedMode || (g_requestedMode == "REAL" && !g_realModeConfirmed))
   {
      SendExecutionAck(sigId, "0", symbolHint, dir, g_cfgLots, 0, 0, 0, 0, "RISK_BLOCKED", "Account mode mismatch or REAL mode unconfirmed");
      return;
   }

   string riskReason = "";
   if(!CheckRiskGuards(riskReason))
   {
      SendExecutionAck(sigId, "0", symbolHint, dir, g_cfgLots, 0, 0, 0, 0, "RISK_BLOCKED", riskReason);
      return;
   }

   if(CountEaOpenPositions() >= g_cfgMaxPositions)
   {
      SendExecutionAck(sigId, "0", symbolHint, dir, g_cfgLots, 0, 0, 0, 0, "RISK_BLOCKED", "Max open positions reached");
      return;
   }

   RefreshRates();
   string sym   = ResolveBrokerSymbol(symbolHint);
   int digits   = (int)MarketInfo(sym, MODE_DIGITS);
   double pt    = MarketInfo(sym, MODE_POINT);
   double pip   = GetPipSize(sym);
   double minStop = MarketInfo(sym, MODE_STOPLEVEL) * pt;
   double lots  = NormalizeLots(sym, g_cfgLots);
   int orderType = (dir == "BUY") ? OP_BUY : OP_SELL;
   double entry = (orderType == OP_BUY) ? MarketInfo(sym, MODE_ASK) : MarketInfo(sym, MODE_BID);

   double sl = 0.0;
   if(g_cfgSlMode == "PRICE")
   {
      sl = (orderType == OP_BUY) ? entry - g_cfgSlPriceDist : entry + g_cfgSlPriceDist;
   }
   else if(g_cfgSlMode == "ATR" && suggestedSl > 0.0)
   {
      sl = suggestedSl;
   }
   else
   {
      sl = (orderType == OP_BUY) ? entry - g_cfgSlPips * pip : entry + g_cfgSlPips * pip;
   }
   sl = NormalizeDouble(sl, digits);

   if(g_cfgRequireSl && (sl <= 0.0 || (orderType == OP_BUY && entry - sl < minStop) || (orderType == OP_SELL && sl - entry < minStop)))
   {
      // Adjust SL outward to satisfy broker STOPLEVEL while keeping protection active
      if(g_cfgRequireSl)
      {
         double safeDist = MathMax(minStop + 5 * pt, g_cfgSlPips * pip);
         sl = (orderType == OP_BUY) ? NormalizeDouble(entry - safeDist, digits) : NormalizeDouble(entry + safeDist, digits);
      }
   }

   if(g_cfgRequireSl && sl <= 0.0)
   {
      SendExecutionAck(sigId, "0", sym, dir, lots, entry, 0, 0, 0, "REJECTED", "Mandatory Stop Loss could not be computed");
      return;
   }

   double tp = 0.0;
   if(g_cfgTpPips > 0.0)
   {
      tp = (orderType == OP_BUY) ? NormalizeDouble(entry + g_cfgTpPips * pip, digits) : NormalizeDouble(entry - g_cfgTpPips * pip, digits);
   }
   else if(suggestedTp > 0.0)
   {
      tp = NormalizeDouble(suggestedTp, digits);
   }

   string commentTag = "SE:" + StringSubstr(sigId, 0, 24);
   int ticket = OrderSend(sym, orderType, lots, entry, InpSlippagePoints, sl, tp, commentTag, InpMagicNumber, 0, (orderType == OP_BUY) ? clrLime : clrRed);
   if(ticket > 0)
   {
      MarkSignalExecuted(sigId);
      if(IsCloudPaired())
         SendExecutionAck(sigId, IntegerToString(ticket), sym, dir, lots, entry, sl, tp, 0.0, "FILLED", "Executed on MT4");
   }
   else
   {
      int err = GetLastError();
      g_lastError = "OrderSend error #" + IntegerToString(err);
      if(IsCloudPaired())
         SendExecutionAck(sigId, "0", sym, dir, lots, entry, sl, tp, 0.0, "REJECTED", g_lastError);
   }
}

//+------------------------------------------------------------------+
//| Multi-Timeframe Signal Flow Engine (1m + 5m + 15m + 1h Consensus)|
//+------------------------------------------------------------------+
string EvaluateSingleTimeframeMT4(ENUM_TIMEFRAMES tf, double &outScore)
{
   outScore = 0.0;
   int bars = iBars(_Symbol, tf);
   if(bars < 55) return "WARM";

   double lastClose = iClose(_Symbol, tf, 0);
   if(lastClose <= 0.0) return "WARM";

   int buyVotes = 0, sellVotes = 0, totalVotes = 0;
   double deadband = 0.00015;

   int emaPeriods[3] = {9, 20, 50};
   for(int e = 0; e < 3; e++)
   {
      double ma = iMA(_Symbol, tf, emaPeriods[e], 0, MODE_EMA, PRICE_CLOSE, 0);
      if(ma > 0.0)
      {
         double diff = (lastClose - ma) / ma;
         if(diff > deadband) buyVotes++;
         else if(diff < -deadband) sellVotes++;
         totalVotes++;
      }
   }

   int smaPeriods[4] = {10, 20, 50, 200};
   for(int s = 0; s < 4; s++)
   {
      if(bars < smaPeriods[s]) continue;
      double ma = iMA(_Symbol, tf, smaPeriods[s], 0, MODE_SMA, PRICE_CLOSE, 0);
      if(ma > 0.0)
      {
         double diff = (lastClose - ma) / ma;
         if(diff > deadband) buyVotes++;
         else if(diff < -deadband) sellVotes++;
         totalVotes++;
      }
   }

   double rsi = iRSI(_Symbol, tf, 14, PRICE_CLOSE, 0);
   if(rsi > 0.0)
   {
      if(rsi <= 30.0 || rsi >= 54.0) buyVotes++;
      else if(rsi >= 70.0 || rsi <= 46.0) sellVotes++;
      totalVotes++;
   }

   double macdMain = iMACD(_Symbol, tf, 12, 26, 9, PRICE_CLOSE, MODE_MAIN, 0);
   double macdSig  = iMACD(_Symbol, tf, 12, 26, 9, PRICE_CLOSE, MODE_SIGNAL, 0);
   double macdHist = macdMain - macdSig;
   double macdThresh = lastClose * 0.00005;
   if(macdHist > macdThresh) buyVotes++;
   else if(macdHist < -macdThresh) sellVotes++;
   totalVotes++;

   double stoch = iStochastic(_Symbol, tf, 14, 1, 3, MODE_SMA, 0, MODE_MAIN, 0);
   if(stoch <= 20.0 || stoch >= 55.0) buyVotes++;
   else if(stoch >= 80.0 || stoch <= 45.0) sellVotes++;
   totalVotes++;

   double baseClose = iClose(_Symbol, tf, 12);
   if(baseClose > 0.0)
   {
      double roc = ((lastClose - baseClose) / baseClose) * 100.0;
      if(roc > 0.05) buyVotes++;
      else if(roc < -0.05) sellVotes++;
      totalVotes++;
   }

   double cci = iCCI(_Symbol, tf, 20, PRICE_TYPICAL, 0);
   if(cci >= 25.0) buyVotes++;
   else if(cci <= -25.0) sellVotes++;
   totalVotes++;

   if(totalVotes == 0) return "WARM";
   outScore = (double)(buyVotes - sellVotes) / (double)totalVotes;
   if(outScore >= 0.15) return "BUY";
   if(outScore <= -0.15) return "SELL";
   return "NEUTRAL";
}

void EvaluateDirectSignalFlow()
{
   double s1 = 0.0, s5 = 0.0, s15 = 0.0, s60 = 0.0;
   g_tfM1Status  = EvaluateSingleTimeframeMT4(PERIOD_M1, s1);
   g_tfM5Status  = EvaluateSingleTimeframeMT4(PERIOD_M5, s5);
   g_tfM15Status = EvaluateSingleTimeframeMT4(PERIOD_M15, s15);
   g_tfH1Status  = EvaluateSingleTimeframeMT4(PERIOD_H1, s60);

   string dir = "";
   if(InpRequireAllFourTf)
   {
      g_lastSignalScore = (s1 + s5 + s15 + s60) / 4.0;
      if(g_tfM1Status == "BUY" && g_tfM5Status == "BUY" && g_tfM15Status == "BUY" && g_tfH1Status == "BUY")
      {
         g_lastSignalAction = "ALL_BUY";
         dir = "BUY";
      }
      else if(g_tfM1Status == "SELL" && g_tfM5Status == "SELL" && g_tfM15Status == "SELL" && g_tfH1Status == "SELL")
      {
         g_lastSignalAction = "ALL_SELL";
         dir = "SELL";
      }
      else
      {
         g_lastSignalAction = "WAIT_4TF";
         return;
      }
   }
   else
   {
      double sf = 0.0;
      string single = EvaluateSingleTimeframeMT4(InpSignalTimeframe, sf);
      g_lastSignalScore = sf;
      if(single == "BUY" || single == "SELL")
      {
         g_lastSignalAction = single;
         dir = single;
      }
      else
      {
         g_lastSignalAction = single;
         return;
      }
   }

   // Direct execution runs only when No-Login mode is active (not Cloud-paired)
   if(IsCloudPaired() || !InpDirectSignalFlow) return;

   ENUM_TIMEFRAMES anchorTf = InpRequireAllFourTf ? PERIOD_M5 : InpSignalTimeframe;
   datetime barTime = iTime(_Symbol, anchorTf, 0);
   if(barTime <= 0) return;
   string sigId = StringFormat("FLOW_%s_4TF_%d_%s", _Symbol, (int)barTime, dir);
   if(!IsSignalAlreadyExecuted(sigId))
   {
      ExecuteCloudSignal(sigId, dir, _Symbol, 0.0, 0.0);
   }
}

//+------------------------------------------------------------------+
//| Cloud Sync (Heartbeat, Config Pull, Signals, Commands)           |
//+------------------------------------------------------------------+
void SyncWithCloud()
{
   g_lastPollTime = TimeCurrent();
   if(!IsConnected() || !IsCloudPaired())
   {
      g_consecutiveFailures++;
      return;
   }

   string detectedMode = IsDemo() ? "DEMO" : "REAL";
   double dailyPnl = 0.0, monthlyPnl = 0.0;
   ComputeClosedPerformance(dailyPnl, monthlyPnl);
   double ddPct = (g_peakEquity > 0.0) ? MathMax(0.0, ((g_peakEquity - AccountEquity()) / g_peakEquity) * 100.0) : 0.0;

   string posJson = BuildOpenPositionsJson();
   string payload = StringFormat(
      "{\"userId\":\"%s\",\"accountId\":\"%s\",\"platform\":\"MT4\",\"brokerName\":\"%s\",\"brokerServer\":\"%s\","
      "\"accountLogin\":\"%s\",\"detectedAccountType\":\"%s\",\"accountCurrency\":\"%s\",\"balance\":%.2f,\"equity\":%.2f,"
      "\"freeMargin\":%.2f,\"dailyPnl\":%.2f,\"monthlyPnl\":%.2f,\"drawdownPercent\":%.2f,\"terminalBuild\":\"%d\","
      "\"eaVersion\":\"1.00\",\"openPositions\":%s}",
      JsonEscape(InpUserId),
      JsonEscape(InpAccountId),
      JsonEscape(AccountCompany()),
      JsonEscape(AccountServer()),
      IntegerToString(AccountNumber()),
      detectedMode,
      JsonEscape(AccountCurrency()),
      AccountBalance(),
      AccountEquity(),
      AccountFreeMargin(),
      dailyPnl,
      monthlyPnl,
      ddPct,
      TerminalInfoInteger(TERMINAL_BUILD),
      posJson
   );

   string url = InpBridgeBaseUrl + "/api/v1/ea/heartbeat";
   string headers = "Content-Type: application/json\r\nX-EA-Token: " + InpEaToken + "\r\n";
   char post[];
   char result[];
   string resHeaders;
   StringToCharArray(payload, post, 0, WHOLE_ARRAY, CP_UTF8);
   ArrayResize(post, ArraySize(post) - 1);

   ResetLastError();
   int code = WebRequest("POST", url, headers, 5000, post, result, resHeaders);
   if(code == 200)
   {
      g_consecutiveFailures = 0;
      g_lastSuccessTime = TimeCurrent();
      g_lastError = "";
      string resp = CharArrayToString(result, 0, WHOLE_ARRAY, CP_UTF8);
      ApplyCloudResponse(resp);
   }
   else
   {
      g_consecutiveFailures++;
      g_lastError = (code == -1) ? "Enable WebRequest URL in MT4 Tools->Options (" + IntegerToString(GetLastError()) + ")" : "HTTP " + IntegerToString(code);
   }
}

void ApplyCloudResponse(string json)
{
   g_cloudAutoEnabled      = JsonGetBool(json, "autoTradingEnabled", g_cloudAutoEnabled);
   g_requestedMode         = JsonGetString(json, "requestedMode", g_requestedMode);
   g_realModeConfirmed     = JsonGetBool(json, "realModeConfirmed", g_realModeConfirmed);
   g_riskLimitHalted       = JsonGetBool(json, "riskLimitHalted", g_riskLimitHalted);
   g_cfgLots               = JsonGetDouble(json, "lotSize", g_cfgLots);
   g_cfgMaxPositions       = (int)JsonGetDouble(json, "maxOpenPositions", g_cfgMaxPositions);
   g_cfgSlMode             = JsonGetString(json, "stopLossMode", g_cfgSlMode);
   g_cfgSlPips             = JsonGetDouble(json, "stopLossPips", g_cfgSlPips);
   g_cfgSlPriceDist        = JsonGetDouble(json, "stopLossPriceDistance", g_cfgSlPriceDist);
   g_cfgTpPips             = JsonGetDouble(json, "takeProfitPips", g_cfgTpPips);
   g_cfgRequireSl          = JsonGetBool(json, "requireStopLoss", g_cfgRequireSl);
   g_cfgTrailingEnabled    = JsonGetBool(json, "trailingEnabled", g_cfgTrailingEnabled);
   g_cfgTrailActPips       = JsonGetDouble(json, "trailingActivationPips", g_cfgTrailActPips);
   g_cfgTrailDistPips      = JsonGetDouble(json, "trailingDistancePips", g_cfgTrailDistPips);
   g_cfgTrailStepPips      = JsonGetDouble(json, "trailingStepPips", g_cfgTrailStepPips);
   g_cfgBeEnabled          = JsonGetBool(json, "breakEvenEnabled", g_cfgBeEnabled);
   g_cfgBeTriggerPips      = JsonGetDouble(json, "breakEvenTriggerPips", g_cfgBeTriggerPips);
   g_cfgBeLockPips         = JsonGetDouble(json, "breakEvenLockPips", g_cfgBeLockPips);
   g_cfgProfitLockEnabled  = JsonGetBool(json, "profitLockEnabled", g_cfgProfitLockEnabled);
   g_cfgProfitLockUsd      = JsonGetDouble(json, "profitLockTriggerUsd", g_cfgProfitLockUsd);
   g_cfgProfitLockPct      = JsonGetDouble(json, "profitLockPercent", g_cfgProfitLockPct);
   g_cfgPartialEnabled     = JsonGetBool(json, "partialCloseEnabled", g_cfgPartialEnabled);
   g_cfgPartialTriggerPips = JsonGetDouble(json, "partialCloseTriggerPips", g_cfgPartialTriggerPips);
   g_cfgPartialPct         = JsonGetDouble(json, "partialClosePercent", g_cfgPartialPct);
   g_cfgMaxDailyLossPct    = JsonGetDouble(json, "maxDailyLossPercent", g_cfgMaxDailyLossPct);
   g_cfgMaxDrawdownPct     = JsonGetDouble(json, "maxDrawdownPercent", g_cfgMaxDrawdownPct);

   // Process pending CLOSE_ALL command if present
   string cmdId   = JsonGetString(json, "pendingCommandId", "");
   string cmdType = JsonGetString(json, "pendingCommandType", "");
   if(StringLen(cmdId) > 0 && cmdType == "CLOSE_ALL")
   {
      CloseAllPositions("Cloud Emergency Close-All");
      SendCommandAck(cmdId, "ACKED", "Closed all MT4 positions");
   }

   // Process pending trade signal
   string sigId = JsonGetString(json, "pendingSignalId", "");
   if(StringLen(sigId) > 0)
   {
      string sigDir  = JsonGetString(json, "pendingSignalDirection", "");
      string sigSym  = JsonGetString(json, "pendingSignalSymbol", "XAUUSD");
      double sugSl   = JsonGetDouble(json, "pendingSignalSl", 0.0);
      double sugTp   = JsonGetDouble(json, "pendingSignalTp", 0.0);
      if(sigDir == "BUY" || sigDir == "SELL")
      {
         ExecuteCloudSignal(sigId, sigDir, sigSym, sugSl, sugTp);
      }
   }
}

void SendExecutionAck(string sigId, string ticket, string sym, string dir, double lots, double entry, double sl, double tp, double profit, string status, string note)
{
   string payload = StringFormat(
      "{\"userId\":\"%s\",\"accountId\":\"%s\",\"platform\":\"MT4\",\"signalId\":\"%s\",\"ticket\":\"%s\","
      "\"symbol\":\"%s\",\"direction\":\"%s\",\"lots\":%.2f,\"entryPrice\":%.5f,\"stopLoss\":%.5f,"
      "\"takeProfit\":%.5f,\"profitUsd\":%.2f,\"status\":\"%s\",\"note\":\"%s\"}",
      JsonEscape(InpUserId), JsonEscape(InpAccountId), JsonEscape(sigId), JsonEscape(ticket),
      JsonEscape(sym), dir, lots, entry, sl, tp, profit, status, JsonEscape(note)
   );
   PostJson(InpBridgeBaseUrl + "/api/v1/ea/ack-execution", payload);
}

void SendCommandAck(string cmdId, string status, string msg)
{
   string payload = StringFormat(
      "{\"userId\":\"%s\",\"accountId\":\"%s\",\"commandId\":\"%s\",\"status\":\"%s\",\"resultMessage\":\"%s\"}",
      JsonEscape(InpUserId), JsonEscape(InpAccountId), JsonEscape(cmdId), status, JsonEscape(msg)
   );
   PostJson(InpBridgeBaseUrl + "/api/v1/ea/command-ack", payload);
}

void PostJson(string url, string payload)
{
   string headers = "Content-Type: application/json\r\nX-EA-Token: " + InpEaToken + "\r\n";
   char post[], result[];
   string resHeaders;
   StringToCharArray(payload, post, 0, WHOLE_ARRAY, CP_UTF8);
   ArrayResize(post, ArraySize(post) - 1);
   WebRequest("POST", url, headers, 5000, post, result, resHeaders);
}

string BuildOpenPositionsJson()
{
   string arr = "[";
   bool first = true;
   for(int i = OrdersTotal() - 1; i >= 0; i--)
   {
      if(!OrderSelect(i, SELECT_BY_POS, MODE_TRADES)) continue;
      if(OrderMagicNumber() != InpMagicNumber) continue;
      int type = OrderType();
      if(type != OP_BUY && type != OP_SELL) continue;
      if(!first) arr += ",";
      first = false;
      double curPx = (type == OP_BUY) ? MarketInfo(OrderSymbol(), MODE_BID) : MarketInfo(OrderSymbol(), MODE_ASK);
      string tStatus = g_cfgTrailingEnabled ? "TRAILING" : (g_cfgBeEnabled ? "BREAKEVEN" : "ARMED");
      arr += StringFormat(
         "{\"ticket\":\"%d\",\"symbol\":\"%s\",\"direction\":\"%s\",\"lots\":%.2f,"
         "\"entryPrice\":%.5f,\"currentPrice\":%.5f,\"stopLoss\":%.5f,\"takeProfit\":%.5f,"
         "\"floatingProfit\":%.2f,\"trailingStatus\":\"%s\"}",
         OrderTicket(), JsonEscape(OrderSymbol()), (type == OP_BUY) ? "BUY" : "SELL",
         OrderLots(), OrderOpenPrice(), curPx, OrderStopLoss(), OrderTakeProfit(),
         OrderProfit() + OrderSwap() + OrderCommission(), tStatus
      );
   }
   arr += "]";
   return arr;
}

void ComputeClosedPerformance(double &dailyPnl, double &monthlyPnl)
{
   dailyPnl = 0.0; monthlyPnl = 0.0;
   MqlDateTime nowDt, closeDt;
   TimeToStruct(TimeGMT(), nowDt);
   for(int i = OrdersHistoryTotal() - 1; i >= 0; i--)
   {
      if(!OrderSelect(i, SELECT_BY_POS, MODE_HISTORY)) continue;
      if(OrderMagicNumber() != InpMagicNumber) continue;
      if(OrderType() != OP_BUY && OrderType() != OP_SELL) continue;
      TimeToStruct(OrderCloseTime(), closeDt);
      double net = OrderProfit() + OrderSwap() + OrderCommission();
      if(closeDt.year == nowDt.year && closeDt.mon == nowDt.mon)
      {
         monthlyPnl += net;
         if(closeDt.day == nowDt.day) dailyPnl += net;
      }
   }
}

void RenderChartHud()
{
   string conn = !IsCloudPaired()
      ? (InpDirectSignalFlow ? "DIRECT SIGNAL FLOW" : "AWAITING CLOUD ID")
      : ((g_lastSuccessTime > 0 && TimeCurrent() - g_lastSuccessTime < 30) ? "CLOUD CONNECTED" : "RECONNECTING");
   string mode = IsDemo() ? "DEMO" : "REAL";
   Comment(
      "=== Sniper Entry MT4 Bridge ===\n",
      "Status: ", conn, " | Account: ", mode, " (", AccountCompany(), ")\n",
      "4-TF Check: M1=", g_tfM1Status, " | M5=", g_tfM5Status, " | M15=", g_tfM15Status, " | H1=", g_tfH1Status, "\n",
      "Decision: ", g_lastSignalAction, " (score ", DoubleToString(g_lastSignalScore, 2), ")\n",
      "Balance: ", DoubleToString(AccountBalance(), 2), " ", AccountCurrency(),
      " | Equity: ", DoubleToString(AccountEquity(), 2), "\n",
      "Auto Trade: ", (g_cloudAutoEnabled && InpAllowAutoTrade) ? "ON" : "OFF",
      " | Open EA Trades: ", CountEaOpenPositions(), "/", g_cfgMaxPositions, "\n",
      (StringLen(g_lastError) > 0 ? "Last Error: " + g_lastError : "SL + Trailing Protection: ACTIVE")
   );
}

//+------------------------------------------------------------------+
//| Lightweight Safe JSON Helpers (Zero external dependencies)       |
//+------------------------------------------------------------------+
string JsonEscape(string s)
{
   StringReplace(s, "\\", "\\\\");
   StringReplace(s, "\"", "\\\"");
   return s;
}

string JsonGetString(string json, string key, string fallback)
{
   string pattern = "\"" + key + "\":\"";
   int start = StringFind(json, pattern);
   if(start < 0) return fallback;
   start += StringLen(pattern);
   int end = StringFind(json, "\"", start);
   if(end < start) return fallback;
   return StringSubstr(json, start, end - start);
}

bool JsonGetBool(string json, string key, bool fallback)
{
   string pattern = "\"" + key + "\":";
   int start = StringFind(json, pattern);
   if(start < 0) return fallback;
   string tail = StringSubstr(json, start + StringLen(pattern), 6);
   if(StringFind(tail, "true") == 0) return true;
   if(StringFind(tail, "false") == 0) return false;
   return fallback;
}

double JsonGetDouble(string json, string key, double fallback)
{
   string pattern = "\"" + key + "\":";
   int start = StringFind(json, pattern);
   if(start < 0) return fallback;
   start += StringLen(pattern);
   int len = StringLen(json);
   string num = "";
   for(int i = start; i < len; i++)
   {
      ushort ch = StringGetCharacter(json, i);
      if((ch >= '0' && ch <= '9') || ch == '.' || ch == '-') num += ShortToString(ch);
      else if(StringLen(num) > 0) break;
   }
   return (StringLen(num) > 0) ? StringToDouble(num) : fallback;
}
//+------------------------------------------------------------------+
