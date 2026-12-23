import unittest
from decimal import Decimal

from calculate_spc_baselines import (
    calculate_baseline,
    select_reference_products,
    format_decimal,
)


class CalculateSpcBaselinesTest(unittest.TestCase):

    def test_known_series(self):
        values = list(map(Decimal, ("1.40", "1.42", "1.41")))

        self.assertEqual(
            tuple(map(format_decimal, calculate_baseline(values))),
            ("1.410000", "0.015000", "1.449900", "1.370100", "0.049005"),
        )

    def test_invalid_baseline_samples(self):
        for values in (["1.4"], ["1.4", "1.4"]):
            with self.subTest(values=values):
                with self.assertRaises(ValueError):
                    calculate_baseline(list(map(Decimal, values)))

    def test_selects_complete_products_chronologically_without_overlap(self):
        def run(product_id, position, run_id, date, result="OK", torque="1.4"):
            return {
                "source": {
                    "productId": product_id,
                    "runId": run_id,
                    "date": date,
                },
                "measurement": {
                    "position": position,
                    "result": result,
                    "finalTorqueNm": torque,
                    "finalAngleDeg": "100",
                    "totalTimeSec": "2",
                },
            }

        runs = [
            run("3", "L", "5", "2024-09-06 10:02:00"),
            run("3", "R", "6", "2024-09-06 10:02:01"),
            run("1", "L", "1", "2024-09-06 10:00:00"),
            run("1", "R", "2", "2024-09-06 10:00:01"),
            run("4", "L", "7", "2024-09-06 10:03:00"),
            run("4", "R", "8", "2024-09-06 10:03:01", result="NOK"),
            run("2", "L", "3", "2024-09-06 10:01:00"),
            run("2", "R", "4", "2024-09-06 10:01:01"),
            run("5", "L", "9", "2024-09-06 10:04:00"),
            run("6", "L", "10", "2024-09-06 10:05:00"),
            run("6", "R", "11", "2024-09-06 10:05:01", torque=None),
        ]

        products, reference, evaluation, excluded = select_reference_products(
            runs, ["6", "3", "4", "1", "5", "2"], reference_count=2
        )

        self.assertEqual(reference, ["1", "2"])
        self.assertEqual(evaluation, ["3"])
        self.assertEqual(excluded, ["4", "5", "6"])
        self.assertTrue(set(reference).isdisjoint(evaluation))
        self.assertEqual(len(products["1"]), 2)

        # 같은 입력의 순서를 바꿔도 기준 표본 및 검증 표본이 동일하다.
        _, reference_again, evaluation_again, excluded_again = select_reference_products(
            reversed(runs), ["2", "5", "1", "4", "3", "6"], reference_count=2
        )
        self.assertEqual((reference, evaluation, excluded),
                         (reference_again, evaluation_again, excluded_again))


if __name__ == "__main__":
    unittest.main()
