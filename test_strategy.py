import unittest
from strategy import candidate
from datetime import date,timedelta

class StrategyTests(unittest.TestCase):
    def bars(self):
        return [dict(date=str(date(2026,1,1)+timedelta(days=i)),open=100,high=101,low=99,close=100) for i in range(60)]
    def test_short(self):
        self.assertEqual(candidate(self.bars()[:20],10000,.01)["status"],"insufficient_history")
    def test_flat(self):
        self.assertEqual(candidate(self.bars(),10000,.01)["status"],"no_candidate")
    def test_breakout_rejected(self):
        b=self.bars()
        b[-1].update(open=110,high=111,low=109,close=110)
        self.assertEqual(candidate(b,10000,.01)["status"],"no_candidate")
    def test_candidate(self):
        b=self.bars()
        for i in range(60):
            c=100+i*.1
            b[i].update(open=c,high=c+1,low=c-1,close=c)
        b[0]["high"]=150
        r=candidate(b,10000,.01)
        self.assertEqual(r["status"],"technical_candidate")
        self.assertLess(r["stop"],r["entry"])
        self.assertGreaterEqual(min(r["sizing"]["reward_risk"]),2)
