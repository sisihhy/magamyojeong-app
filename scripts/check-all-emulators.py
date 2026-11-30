#!/usr/bin/env python3
"""Run current project security checks against localhost only."""
import runpy
for script in ['scripts/check-review-emulators.py','scripts/check-features-emulators.py']:
    runpy.run_path(script,run_name='__main__')
