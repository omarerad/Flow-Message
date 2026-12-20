"""Negative checks for the independent MMS validator."""
import unittest

from mock_mmsc import ASSETS, validate


class WireTests(unittest.TestCase):
    golden = (ASSETS.parents[2] / "test/resources/mms/send.pdu").read_bytes()

    def test_known_request(self):
        self.assertEqual(validate(self.golden), (b"lab", 1, None, 1))

    def test_corruption(self):
        for original, bad in [(b"/TYPE=PLMN", b"/TYPE=XXXX"),
                              (b"<smil>", b"<root>"),
                              (b'\xc0"', b"\xc0!"),
                              (b'src="a.txt"', b'src="b.txt"'),
                              (b"\xb3\x89", b"\xa3\x89")]:
            with self.subTest(field=original), self.assertRaises(ValueError):
                validate(self.golden.replace(original, bad, 1))

    def test_lengths(self):
        for data in [self.golden[:-1], self.golden + b"x"]:
            with self.assertRaises(ValueError):
                validate(data)


if __name__ == "__main__":
    unittest.main()
