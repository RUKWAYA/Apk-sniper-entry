//+------------------------------------------------------------------+
//|                                              SniperEntry_MT5.mq5 |
//|                        Universal MT5 Auto-Trading Bridge EA      |
//|         Supports ANY MT5 Broker (Demo & Real), CTrade Execution  |
//+------------------------------------------------------------------+
#property copyright "Sniper Entry Platform"
#property version   "1.00"
#property strict

#include <Trade\Trade.mqh>
#include <Trade\PositionInfo.mqh>
#include <Trade\AccountInfo.mqh>

CTrade        m_trade;
CPositionInfo m_pos;
CAccountInfo  m_acct;

//--- Connection Settings (match your Sniper Entry Android app)
input string InpBridgeBaseUrl    = "https://us-central1-gen-lang-client-0405371355.cloudfunctions.net/eaBridge";
input string InpUserId           = "";          // Firebase UID shown in Sniper Entry app
input string InpAccountId        = "";          // Account ID shown in Sniper Entry app
input string InpEaToken          = "";          // Secret Pairing Token (shown once on connect)
input int    InpPollSeconds      = 3;           // Heartbeat & Signal poll interval (sec)
input ulong  InpMagicNumber      = 261215;      // Unique MT5 EA Magic Number
input int    InpDeviationPoints  = 30;          // Max deviation in points

//--- Fallback Local Defaults (overridden dynamically by Cloud App settings)
input bool   InpAllowAutoTrade   = true;        // Master local safety switch
input double InpDefaultLots      = 0.01;
input double InpDefaultSlPips    = 30.0;
input double InpDefaultTpPips    = 60.0;
input bool   InpRequireStopLoss  = true;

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

string   g_executedFile          = "SniperEntry_MT5_ExecutedSignals.txt";

//+------------------------------------------------------------------+
//| Expert initialization function                                   |
//+------------------------------------------------------------------+
int OnInit()
{
   m_trade.SetExpertMagicNumber(InpMagicNumber);
   m_trade.SetDeviationInPoints(InpDeviationPoints);
   g_cfgLots      = InpDefaultLots;
   g_cfgSlPips    = InpDefaultSlPips;
   g_cfgTpPips    = InpDefaultTpPips;
   g_cfgRequireSl = InpRequireStopLoss;
   g_peakEquity   = MathMax(m_acct.Equity(), m_acct.Balance());
   UpdateDailyEquityAnchor();
   EventSetTimer(1);
   SyncWithCloud();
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
}

void OnTimer()
{
   ManageOpenPositions();
   int backoff = (g_consecutiveFailures > 0) ? MathMin(60, InpPollSeconds * (int)MathPow(2, MathMin(g_consecutiveFailures, 4))) : InpPollSeconds;
   if(TimeCurrent() - g_lastPollTime >= backoff)
   {
      SyncWithCloud();
   }
   RenderChartHud();
}

//+------------------------------------------------------------------+
//| MT5 Account Mode & Risk Guards                                   |
//+------------------------------------------------------------------+
string DetectMt5AccountType()
{
   ENUM_ACCOUNT_TRADE_MODE mode = m_acct.TradeMode();
   if(mode == ACCOUNT_TRADE_MODE_REAL) return "REAL";
   return "DEMO";
}

void UpdateDailyEquityAnchor()
{
   MqlDateTime dt;
   TimeToStruct(TimeGMT(), dt);
   string today = StringFormat("%04d-%02d-%02d", dt.year, dt.mon, dt.day);
   if(today != g_dayKey)
   {
      g_dayKey = today;
      g_dayStartEquity = MathMax(m_acct.Equity(), m_acct.Balance());
   }
   if(m_acct.Equity() > g_peakEquity) g_peakEquity = m_acct.Equity();
}

bool CheckRiskGuards(string &outReason)
{
   UpdateDailyEquityAnchor();
   double eq = m_acct.Equity();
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
//| Universal MT5 Broker Symbol, Filling Mode & Lot Normalization    |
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
   return _Symbol;
}

void ConfigureFillingMode(string sym)
{
   uint filling = (uint)SymbolInfoInteger(sym, SYMBOL_FILLING_MODE);
   if((filling & SYMBOL_FILLING_FOK) == SYMBOL_FILLING_FOK)
      m_trade.SetTypeFilling(ORDER_FILLING_FOK);
   else if((filling & SYMBOL_FILLING_IOC) == SYMBOL_FILLING_IOC)
      m_trade.SetTypeFilling(ORDER_FILLING_IOC);
   else
      m_trade.SetTypeFilling(ORDER_FILLING_RETURN);
}

double GetPipSize(string sym)
{
   double pt = SymbolInfoDouble(sym, SYMBOL_POINT);
   int digits = (int)SymbolInfoInteger(sym, SYMBOL_DIGITS);
   if(digits == 3 || digits == 5) return pt * 10.0;
   if(digits == 2 && (StringFind(sym, "XAU") >= 0 || StringFind(sym, "GOLD") >= 0 || StringFind(sym, "BTC") >= 0))
      return 0.10;
   return pt;
}

double NormalizeLots(string sym, double lots)
{
   double minLot  = SymbolInfoDouble(sym, SYMBOL_VOLUME_MIN);
   double maxLot  = SymbolInfoDouble(sym, SYMBOL_VOLUME_MAX);
   double lotStep = SymbolInfoDouble(sym, SYMBOL_VOLUME_STEP);
   if(lotStep <= 0.0) lotStep = 0.01;
   double stepped = MathFloor(lots / lotStep + 1e-9) * lotStep;
   if(stepped < minLot) stepped = minLot;
   if(stepped > maxLot) stepped = maxLot;
   return NormalizeDouble(stepped, 2);
}

int CountEaOpenPositions()
{
   int count = 0;
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      if(!m_pos.SelectByIndex(i)) continue;
      if(m_pos.Magic() == (long)InpMagicNumber) count++;
   }
   return count;
}

//+------------------------------------------------------------------+
//| Duplicate Signal Prevention                                      |
//+------------------------------------------------------------------+
bool IsSignalAlreadyExecuted(string signalId)
{
   if(StringLen(signalId) == 0) return true;
   if(GlobalVariableCheck("SE_MT5_SIG_" + signalId)) return true;

   string commentTag = "SE:" + StringSubstr(signalId, 0, 24);
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      if(m_pos.SelectByIndex(i) && m_pos.Comment() == commentTag) return true;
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
   GlobalVariableSet("SE_MT5_SIG_" + signalId, (double)TimeCurrent());
   int fh = FileOpen(g_executedFile, FILE_READ | FILE_WRITE | FILE_TXT);
   if(fh != INVALID_HANDLE)
   {
      FileSeek(fh, 0, SEEK_END);
      FileWriteString(fh, signalId + "\n");
      FileClose(fh);
   }
}

//+------------------------------------------------------------------+
//| Trailing Stop, Break-Even, Profit Lock & Partial Close (MT5)     |
//+------------------------------------------------------------------+
void ManageOpenPositions()
{
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      if(!m_pos.SelectByIndex(i)) continue;
      if(m_pos.Magic() != (long)InpMagicNumber) continue;

      ulong ticket    = m_pos.Ticket();
      string sym      = m_pos.Symbol();
      ENUM_POSITION_TYPE type = m_pos.PositionType();
      int digits      = (int)SymbolInfoInteger(sym, SYMBOL_DIGITS);
      double pt       = SymbolInfoDouble(sym, SYMBOL_POINT);
      double pip      = GetPipSize(sym);
      double bid      = SymbolInfoDouble(sym, SYMBOL_BID);
      double ask      = SymbolInfoDouble(sym, SYMBOL_ASK);
      double minStop  = (double)SymbolInfoInteger(sym, SYMBOL_TRADE_STOPS_LEVEL) * pt;
      double openPx   = m_pos.PriceOpen();
      double curSl    = m_pos.StopLoss();
      double curTp    = m_pos.TakeProfit();
      double curPx    = (type == POSITION_TYPE_BUY) ? bid : ask;
      double profitPips = (type == POSITION_TYPE_BUY) ? (curPx - openPx) / pip : (openPx - curPx) / pip;

      // 1. Optional Partial Profit Closing (once per position ticket)
      string partialKey = "SE_MT5_PARTIAL_" + IntegerToString((long)ticket);
      if(g_cfgPartialEnabled && !GlobalVariableCheck(partialKey) && profitPips >= g_cfgPartialTriggerPips)
      {
         double closeLots = NormalizeLots(sym, m_pos.Volume() * (g_cfgPartialPct / 100.0));
         if(closeLots >= SymbolInfoDouble(sym, SYMBOL_VOLUME_MIN) && closeLots < m_pos.Volume())
         {
            ConfigureFillingMode(sym);
            if(m_trade.PositionClosePartial(ticket, closeLots))
            {
               GlobalVariableSet(partialKey, 1.0);
               continue;
            }
         }
      }

      double candidateSl = curSl;

      // 2. Break-Even Stop Loss
      if(g_cfgBeEnabled && profitPips >= g_cfgBeTriggerPips)
      {
         double beSl = (type == POSITION_TYPE_BUY)
            ? NormalizeDouble(openPx + g_cfgBeLockPips * pip, digits)
            : NormalizeDouble(openPx - g_cfgBeLockPips * pip, digits);
         if(type == POSITION_TYPE_BUY && (candidateSl <= 0.0 || beSl > candidateSl)) candidateSl = beSl;
         if(type == POSITION_TYPE_SELL && (candidateSl <= 0.0 || beSl < candidateSl)) candidateSl = beSl;
      }

      // 3. Automatic Profit Locking in USD
      if(g_cfgProfitLockEnabled && m_pos.Profit() >= g_cfgProfitLockUsd && m_pos.Profit() > 0.0)
      {
         double lockRatio = MathMin(90.0, MathMax(10.0, g_cfgProfitLockPct)) / 100.0;
         double lockDist  = MathAbs(curPx - openPx) * lockRatio;
         double lockSl    = (type == POSITION_TYPE_BUY)
            ? NormalizeDouble(openPx + lockDist, digits)
            : NormalizeDouble(openPx - lockDist, digits);
         if(type == POSITION_TYPE_BUY && (candidateSl <= 0.0 || lockSl > candidateSl)) candidateSl = lockSl;
         if(type == POSITION_TYPE_SELL && (candidateSl <= 0.0 || lockSl < candidateSl)) candidateSl = lockSl;
      }

      // 4. Forward-Only Trailing Stop (never moves backwards, never removes protective SL)
      if(g_cfgTrailingEnabled && profitPips >= g_cfgTrailActPips)
      {
         double trailSl = (type == POSITION_TYPE_BUY)
            ? NormalizeDouble(curPx - g_cfgTrailDistPips * pip, digits)
            : NormalizeDouble(curPx + g_cfgTrailDistPips * pip, digits);

         if(type == POSITION_TYPE_BUY)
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

      if(candidateSl > 0.0)
      {
         if(type == POSITION_TYPE_BUY)
         {
            if(curSl > 0.0 && candidateSl <= curSl + pt) continue;
            if(bid - candidateSl < minStop) continue;
         }
         else
         {
            if(curSl > 0.0 && candidateSl >= curSl - pt) continue;
            if(candidateSl - ask < minStop) continue;
         }
         if(!m_trade.PositionModify(ticket, candidateSl, curTp))
         {
            g_lastError = "PositionModify failed ret=" + IntegerToString((int)m_trade.ResultRetcode());
         }
      }
   }
}

void CloseAllPositions(string reason)
{
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      if(!m_pos.SelectByIndex(i)) continue;
      if(m_pos.Magic() != (long)InpMagicNumber) continue;
      ConfigureFillingMode(m_pos.Symbol());
      m_trade.PositionClose(m_pos.Ticket());
   }
   Print("[SniperEntry MT5] Emergency Close-All executed: ", reason);
}

//+------------------------------------------------------------------+
//| Execute Signal via CTrade with Broker-Safe Filling & SL Guard    |
//+------------------------------------------------------------------+
void ExecuteCloudSignal(string sigId, string dir, string symbolHint, double suggestedSl, double suggestedTp)
{
   if(IsSignalAlreadyExecuted(sigId))
   {
      SendExecutionAck(sigId, "0", symbolHint, dir, g_cfgLots, 0, 0, 0, 0, "DUPLICATE_SKIPPED", "Already executed");
      return;
   }

   if(!InpAllowAutoTrade || !g_cloudAutoEnabled || !TerminalInfoInteger(TERMINAL_TRADE_ALLOWED) || !MQLInfoInteger(MQL_TRADE_ALLOWED))
   {
      SendExecutionAck(sigId, "0", symbolHint, dir, g_cfgLots, 0, 0, 0, 0, "RISK_BLOCKED", "Auto trading disabled or terminal trading locked");
      return;
   }

   string detectedMode = DetectMt5AccountType();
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

   string sym      = ResolveBrokerSymbol(symbolHint);
   ConfigureFillingMode(sym);
   int digits      = (int)SymbolInfoInteger(sym, SYMBOL_DIGITS);
   double pt       = SymbolInfoDouble(sym, SYMBOL_POINT);
   double pip      = GetPipSize(sym);
   double minStop  = (double)SymbolInfoInteger(sym, SYMBOL_TRADE_STOPS_LEVEL) * pt;
   double lots     = NormalizeLots(sym, g_cfgLots);
   bool isBuy      = (dir == "BUY");
   double entry    = isBuy ? SymbolInfoDouble(sym, SYMBOL_ASK) : SymbolInfoDouble(sym, SYMBOL_BID);

   double sl = 0.0;
   if(g_cfgSlMode == "PRICE")
   {
      sl = isBuy ? entry - g_cfgSlPriceDist : entry + g_cfgSlPriceDist;
   }
   else if(g_cfgSlMode == "ATR" && suggestedSl > 0.0)
   {
      sl = suggestedSl;
   }
   else
   {
      sl = isBuy ? entry - g_cfgSlPips * pip : entry + g_cfgSlPips * pip;
   }
   sl = NormalizeDouble(sl, digits);

   if(g_cfgRequireSl && (sl <= 0.0 || (isBuy && entry - sl < minStop) || (!isBuy && sl - entry < minStop)))
   {
      double safeDist = MathMax(minStop + 5 * pt, g_cfgSlPips * pip);
      sl = isBuy ? NormalizeDouble(entry - safeDist, digits) : NormalizeDouble(entry + safeDist, digits);
   }

   if(g_cfgRequireSl && sl <= 0.0)
   {
      SendExecutionAck(sigId, "0", sym, dir, lots, entry, 0, 0, 0, "REJECTED", "Mandatory Stop Loss could not be computed");
      return;
   }

   double tp = 0.0;
   if(g_cfgTpPips > 0.0)
   {
      tp = isBuy ? NormalizeDouble(entry + g_cfgTpPips * pip, digits) : NormalizeDouble(entry - g_cfgTpPips * pip, digits);
   }
   else if(suggestedTp > 0.0)
   {
      tp = NormalizeDouble(suggestedTp, digits);
   }

   string commentTag = "SE:" + StringSubstr(sigId, 0, 24);
   bool ok = isBuy ? m_trade.Buy(lots, sym, entry, sl, tp, commentTag)
                   : m_trade.Sell(lots, sym, entry, sl, tp, commentTag);
   if(ok && (m_trade.ResultRetcode() == TRADE_RETCODE_DONE || m_trade.ResultRetcode() == TRADE_RETCODE_PLACED))
   {
      MarkSignalExecuted(sigId);
      ulong dealOrOrder = (m_trade.ResultDeal() > 0) ? m_trade.ResultDeal() : m_trade.ResultOrder();
      SendExecutionAck(sigId, IntegerToString((long)dealOrOrder), sym, dir, lots, m_trade.ResultPrice(), sl, tp, 0.0, "FILLED", "Executed on MT5");
   }
   else
   {
      g_lastError = "CTrade ret=" + IntegerToString((int)m_trade.ResultRetcode()) + " " + m_trade.ResultRetcodeDescription();
      SendExecutionAck(sigId, "0", sym, dir, lots, entry, sl, tp, 0.0, "REJECTED", g_lastError);
   }
}

//+------------------------------------------------------------------+
//| Cloud Sync (Heartbeat, Config Pull, Signals, Commands)           |
//+------------------------------------------------------------------+
void SyncWithCloud()
{
   g_lastPollTime = TimeCurrent();
   if(!TerminalInfoInteger(TERMINAL_CONNECTED) || StringLen(InpUserId) == 0 || StringLen(InpAccountId) == 0 || StringLen(InpEaToken) == 0)
   {
      g_consecutiveFailures++;
      return;
   }

   string detectedMode = DetectMt5AccountType();
   double dailyPnl = 0.0, monthlyPnl = 0.0;
   ComputeClosedPerformance(dailyPnl, monthlyPnl);
   double ddPct = (g_peakEquity > 0.0) ? MathMax(0.0, ((g_peakEquity - m_acct.Equity()) / g_peakEquity) * 100.0) : 0.0;

   string posJson = BuildOpenPositionsJson();
   string payload = StringFormat(
      "{\"userId\":\"%s\",\"accountId\":\"%s\",\"platform\":\"MT5\",\"brokerName\":\"%s\",\"brokerServer\":\"%s\","
      "\"accountLogin\":\"%s\",\"detectedAccountType\":\"%s\",\"accountCurrency\":\"%s\",\"balance\":%.2f,\"equity\":%.2f,"
      "\"freeMargin\":%.2f,\"dailyPnl\":%.2f,\"monthlyPnl\":%.2f,\"drawdownPercent\":%.2f,\"terminalBuild\":\"%d\","
      "\"eaVersion\":\"1.00\",\"openPositions\":%s}",
      JsonEscape(InpUserId),
      JsonEscape(InpAccountId),
      JsonEscape(m_acct.Company()),
      JsonEscape(m_acct.Server()),
      IntegerToString((long)m_acct.Login()),
      detectedMode,
      JsonEscape(m_acct.Currency()),
      m_acct.Balance(),
      m_acct.Equity(),
      m_acct.FreeMargin(),
      dailyPnl,
      monthlyPnl,
      ddPct,
      TerminalInfoInteger(TERMINAL_BUILD),
      posJson
   );

   string url = InpBridgeBaseUrl + "/api/v1/ea/heartbeat";
   string headers = "Content-Type: application/json\r\nX-EA-Token: " + InpEaToken + "\r\n";
   char post[], result[];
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
      g_lastError = (code == -1) ? "Enable WebRequest URL in MT5 Tools->Options (" + IntegerToString(GetLastError()) + ")" : "HTTP " + IntegerToString(code);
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

   string cmdId   = JsonGetString(json, "pendingCommandId", "");
   string cmdType = JsonGetString(json, "pendingCommandType", "");
   if(StringLen(cmdId) > 0 && cmdType == "CLOSE_ALL")
   {
      CloseAllPositions("Cloud Emergency Close-All");
      SendCommandAck(cmdId, "ACKED", "Closed all MT5 positions");
   }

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
      "{\"userId\":\"%s\",\"accountId\":\"%s\",\"platform\":\"MT5\",\"signalId\":\"%s\",\"ticket\":\"%s\","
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
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      if(!m_pos.SelectByIndex(i)) continue;
      if(m_pos.Magic() != (long)InpMagicNumber) continue;
      if(!first) arr += ",";
      first = false;
      bool isBuy = (m_pos.PositionType() == POSITION_TYPE_BUY);
      string tStatus = g_cfgTrailingEnabled ? "TRAILING" : (g_cfgBeEnabled ? "BREAKEVEN" : "ARMED");
      arr += StringFormat(
         "{\"ticket\":\"%I64u\",\"symbol\":\"%s\",\"direction\":\"%s\",\"lots\":%.2f,"
         "\"entryPrice\":%.5f,\"currentPrice\":%.5f,\"stopLoss\":%.5f,\"takeProfit\":%.5f,"
         "\"floatingProfit\":%.2f,\"trailingStatus\":\"%s\"}",
         m_pos.Ticket(), JsonEscape(m_pos.Symbol()), isBuy ? "BUY" : "SELL",
         m_pos.Volume(), m_pos.PriceOpen(), m_pos.PriceCurrent(), m_pos.StopLoss(), m_pos.TakeProfit(),
         m_pos.Profit() + m_pos.Swap(), tStatus
      );
   }
   arr += "]";
   return arr;
}

void ComputeClosedPerformance(double &dailyPnl, double &monthlyPnl)
{
   dailyPnl = 0.0; monthlyPnl = 0.0;
   MqlDateTime nowDt, dealDt;
   TimeToStruct(TimeGMT(), nowDt);
   datetime monthStart = TimeGMT() - 31 * 86400;
   if(!HistorySelect(monthStart, TimeGMT() + 60)) return;
   int total = HistoryDealsTotal();
   for(int i = 0; i < total; i++)
   {
      ulong dealTicket = HistoryDealGetTicket(i);
      if(dealTicket == 0) continue;
      if(HistoryDealGetInteger(dealTicket, DEAL_MAGIC) != (long)InpMagicNumber) continue;
      if(HistoryDealGetInteger(dealTicket, DEAL_ENTRY) != DEAL_ENTRY_OUT) continue;
      TimeToStruct((datetime)HistoryDealGetInteger(dealTicket, DEAL_TIME), dealDt);
      double net = HistoryDealGetDouble(dealTicket, DEAL_PROFIT)
                 + HistoryDealGetDouble(dealTicket, DEAL_SWAP)
                 + HistoryDealGetDouble(dealTicket, DEAL_COMMISSION);
      if(dealDt.year == nowDt.year && dealDt.mon == nowDt.mon)
      {
         monthlyPnl += net;
         if(dealDt.day == nowDt.day) dailyPnl += net;
      }
   }
}

void RenderChartHud()
{
   string conn = (g_lastSuccessTime > 0 && TimeCurrent() - g_lastSuccessTime < 30) ? "CONNECTED" : "RECONNECTING";
   string mode = DetectMt5AccountType();
   Comment(
      "=== Sniper Entry MT5 Bridge ===\n",
      "Status: ", conn, " | Account: ", mode, " (", m_acct.Company(), ")\n",
      "Balance: ", DoubleToString(m_acct.Balance(), 2), " ", m_acct.Currency(),
      " | Equity: ", DoubleToString(m_acct.Equity(), 2), "\n",
      "Cloud Auto: ", (g_cloudAutoEnabled && InpAllowAutoTrade) ? "ON" : "OFF",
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
