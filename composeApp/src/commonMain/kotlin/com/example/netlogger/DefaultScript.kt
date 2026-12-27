package com.example.netlogger

/** Built-in copy of script/net_script.json. Copied to the data folder on first run so it can be edited. */
const val DEFAULT_SCRIPT_JSON = """{
  "version": 5,
  "title": "WMA Emergency Net",
  "netName": "Western Mass Emergency Net-Berkshire Section",
  "options": [
    {
      "band": "M2",
      "time": "9:00"
    },
    {
      "band": "M6",
      "time": "9:30"
    },
    {
      "band": "CM70",
      "time": "9:45"
    },
    {
      "band": "M125",
      "time": "10:00"
    }
  ],
  "steps": [
    {
      "id": "pre",
      "title": "Pre-announcement",
      "text": "The Western Mass Emergency Net-Berkshire Section starts in 1 minute. Is there any business or does anyone need to use the repeater before I begin?",
      "kind": "script",
      "followups": [],
      "log": []
    },
    {
      "id": "netcall",
      "title": "Net call and description",
      "text": "Good morning, this is {callsign}, my name is {name}, located in {location}, and I will be your net control station for the Western Mass Emergency Net-Berkshire Section {band_spoken}. This net is part of the Amateur Radio Emergency Service and the National Traffic System of the ARRL. The purpose of this net is to pass traffic, conduct ARES business, air announcements of interest to the amateur community and answer any questions about ARES, NTS or other emergency communications topics. This net meets every Sunday morning at {time} local time on the K1FFK {band_spoken} repeater on Mt. Greylock with a PL of 162.2.",
      "kind": "script",
      "followups": [],
      "log": []
    },
    {
      "id": "procedures",
      "title": "Net procedures",
      "text": "This is a directed net. Please do not break the net unless you have emergency or priority traffic. Please do not leave the net without informing net control. When checking in to the net, please give your call phonetically (using proper phonetics) and your power source as commercial or battery. Traffic and announcements will be handled first, followed by general check-ins.",
      "kind": "script",
      "followups": [],
      "log": []
    },
    {
      "id": "traffic",
      "title": "Call for traffic and announcements",
      "text": "I am now looking for any stations with traffic or announcements. Stations with traffic or announcements, please call net control.",
      "kind": "checkins",
      "followups": [],
      "log": []
    },
    {
      "id": "officials",
      "title": "ARES / NTS / other officials",
      "text": "This is {callsign}, net control station for the Western Mass Emergency Net-Berkshire Section. I am now looking for ARES, NTS or other officials. ARES, NTS or other officials, please call net control.",
      "kind": "checkins",
      "followups": [],
      "log": [
        "OFFICIAL"
      ]
    },
    {
      "id": "checkins",
      "title": "General check-ins",
      "text": "I am now looking for stations with or without traffic. Stations with or without traffic, please call net control.",
      "kind": "checkins",
      "followups": [],
      "log": []
    },
    {
      "id": "handle",
      "title": "Handle traffic and announcements",
      "text": "I will now take traffic and announcements, in the order the stations checked in.",
      "kind": "handle",
      "followups": [],
      "log": []
    },
    {
      "id": "final",
      "title": "Last call for check-ins",
      "text": "This is {callsign}, net control station for the Western Mass Emergency Net-Berkshire Section. Are there any further check-ins or other business for the net before I close the net?",
      "kind": "lastcall",
      "followups": [],
      "log": []
    },
    {
      "id": "closing",
      "title": "Closing",
      "text": "The Western Mass Emergency Net-Berkshire Section thanks the Northern Berkshire Amateur Radio Club for the use of the K1FFK repeater. I will now return the repeater to regular amateur use. I want to thank {thanks_brought}those who joined me this morning on the net and those stations who stood by while the net was being conducted. The net is now secure at {secure_time}. This is {callsign} clear. 73.",
      "kind": "closing",
      "followups": [],
      "log": []
    }
  ]
}"""
