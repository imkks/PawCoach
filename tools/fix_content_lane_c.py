#!/usr/bin/env python3
"""Lane C content honesty fixes for core-pack.json (idempotent).

- meta note: 230 -> 229 enriched breeds (verified: care text contains "Scores:")
- "Puppy Course Course" -> "Puppy Course"
- reminder seed "Brush Milo's coat + check ears" -> dog-neutral wording
- every solver: real assessment + safety copy (no PLACEHOLDER), protocol days
  gain a lessonId pointing at the real source lesson (existing 20 map 1:1 onto
  their Woofz programme lessonIds; empty protocol tasks filled from the lesson)
- adds solver-biting / solver-toilet / solver-jumping built from existing
  GoDog + Woofz lessons
Preserves key order and minified JSON shape. Run from repo root or anywhere.
"""
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
PACK = ROOT / "app/src/main/assets/core-pack.json"

# title -> (assessment [(q, [options])], safety)
COPY = {
    "Fix Reactive Barking": (
        [("What does your dog bark at most?",
          ["Other dogs", "People", "Bikes, cars or joggers", "A mix of these"]),
         ("How close can the trigger get before the barking starts?",
          ["Across the street is fine", "Half a street away", "Even far away", "Only when very close"]),
         ("Once barking starts, can your dog still take a treat or look at you?",
          ["Yes, easily", "Sometimes", "No — completely locked on"])],
        "Work at a distance where your dog notices the trigger but can still think and take treats; "
        "if they are lunging and cannot eat, you are too close — calmly create distance instead of "
        "correcting them. Never punish barking or use a choke/prong collar: it adds fear to an already "
        "overwhelmed dog. Keep the leash secure around roads and other dogs, and get a qualified "
        "behaviourist involved if there is snapping, biting, or you feel unsafe holding your dog."),
    "Doorbell Barking Solution": (
        [("What happens when the doorbell rings?",
          ["A few barks, then settles", "Barks until the guest is inside", "Barks, jumps and charges the door"]),
         ("Does your dog bark at recorded doorbell sounds too?",
          ["Yes, every time", "Only the real bell", "Not sure yet"]),
         ("Can your dog settle on a mat or behind a gate while guests arrive?",
          ["Yes", "With practice, maybe", "Not yet"])],
        "Manage the real door while you train: use a gate or leash so your dog cannot practise charging "
        "guests, and ask visitors to text instead of ringing. Practise with recorded sounds at low volume "
        "first — if your dog is already barking hard, the volume is too high. Never shout over the barking "
        "or punish it; that just adds noise and stress. If door behaviour includes growling, snapping or "
        "guarding the doorway, work with a qualified behaviourist before having guests practise with you."),
    "Bye-Bye, Attention Barking": (
        [("When does the barking usually start?",
          ["When I stop paying attention", "At mealtimes / when I eat", "When I'm on calls or working", "In the evening, for no clear reason"]),
         ("What usually happens right after your dog barks?",
          ["I look at or talk to them", "They get a toy, treat or walk", "I tell them to be quiet", "Nothing — I ignore it"]),
         ("Are basic needs covered first — toilet, water, exercise, rest?",
          ["Yes, always", "Mostly", "Not always"])],
        "First rule out a real need: toilet, water, pain, hunger or too little exercise and sleep can all "
        "sound like attention barking. A sudden change in barking, especially in an older dog, is worth a "
        "vet check. While training, everyone in the house must follow the same rule — one person giving in "
        "teaches your dog to bark longer. Never use bark collars or shouting; reward quiet moments instead, "
        "and keep sessions short so your dog can succeed."),
    "Stop Territorial Barking": (
        [("Where does the guarding barking happen?",
          ["At windows / the fence", "At the front door", "In the car", "In the garden or yard"]),
         ("Who sets it off?",
          ["Passers-by", "Visitors coming in", "Other dogs passing", "Delivery people"]),
         ("Can you call your dog away from the window or fence?",
          ["Yes, reliably", "Sometimes", "No — they ignore me"])],
        "Block the view while you train (curtains, frosted film, gates) so your dog is not rehearsing "
        "guard duty all day, and never leave a territorial dog unsupervised at a fence line where fingers "
        "or other dogs can reach through. Do not punish growling or barking — it is a warning signal you "
        "want to keep. If your dog guards people, food or spaces inside the home, or has snapped at a "
        "visitor, get a qualified behaviourist and a vet check before practising with real guests."),
    "Separation Anxiety Starter Kit": (
        [("What do you find when you come home?",
          ["A calm dog", "Chewed doors, frames or furniture", "Toilet accidents", "Complaints about howling or barking"]),
         ("When does the worry start?",
          ["When I pick up keys or put shoes on", "As soon as the door closes", "Only after a while alone", "Not sure"]),
         ("Can your dog relax in another room while you're home?",
          ["Yes, happily", "Only briefly", "No — follows me everywhere"])],
        "Separation anxiety is panic, not naughtiness: never punish damage or accidents you find on return, "
        "and do not leave your dog alone longer than they can cope with while you build up gradually — "
        "arrange a sitter or daycare for real absences. Dogs in panic can injure themselves on doors, "
        "crates and windows, so puppy-proof the exit area. See your vet if there is drooling, vomiting, "
        "self-injury or no progress; medication is sometimes part of a humane plan alongside training."),
    "No More Puppy Nips": (
        [("When does the nipping happen most?",
          ["During play", "When overtired or overexcited", "When being handled or picked up", "Around food or toys"]),
         ("How hard are the nips?",
          ["Mouthing, no marks", "Leaves marks on skin", "Breaks the skin"]),
         ("Does everyone at home respond the same way to nips?",
          ["Yes", "Not really", "It's just me"])],
        "Puppy nipping is normal exploration, so never hit, scruff, hold the muzzle shut or punish a puppy "
        "for it — that teaches fear of hands. Supervise children with the puppy at all times and give the "
        "puppy chew toys and enforced naps; overtired puppies nip far more. If nipping comes with a stiff "
        "body, growling, guarding food or toys, or bites that break skin, see your vet (pain is a common "
        "cause) and a qualified behaviourist rather than pushing through this protocol."),
    "Stop Your Dog from Humping": (
        [("Who or what does your dog hump?",
          ["People", "Other dogs", "Cushions, toys or bedding", "A mix"]),
         ("When does it usually happen?",
          ["When excited or greeting", "During play with other dogs", "In the evening / when tired", "Seems random"]),
         ("Has anything changed recently — new dog, routine, health?",
          ["Yes", "No", "Not sure"])],
        "Humping is usually excitement, stress or habit — never punish, shame or physically pull your dog "
        "off in anger; calmly interrupt, redirect to a known cue or toy, and reward that. Give more "
        "exercise, sniffing time and sleep, since overtired and under-stimulated dogs hump more. See your "
        "vet if it starts suddenly, comes with licking at genitals, discharge, scooting or straining to "
        "urinate, as urinary or skin problems can be the real cause."),
    "Keep Chewing Under Control": (
        [("What gets chewed most?",
          ["Shoes and clothes", "Furniture or skirting", "Walls, doors or crates", "Anything left within reach"]),
         ("When does the chewing happen?",
          ["When left alone", "In the evening", "When bored or under-exercised", "All day, whenever possible"]),
         ("Does your dog have legal chews they actually like?",
          ["Yes, several", "One or two", "Not really"])],
        "Manage first: shoes, cables, medicines and small objects out of reach, and legal chews always "
        "available — chewing is a need, not spite, so never punish a dog for something chewed earlier. "
        "Avoid cooked bones and chews that splinter or break into chunks, and supervise new chews. "
        "Chewing walls, doors or crates when alone can signal separation panic, and chewing with drooling "
        "or appetite change can mean dental pain — both need a vet visit, not just training."),
    "Step-by-Step Reactivity Fix": (
        [("What is your dog reactive to?",
          ["Other dogs", "People", "Bikes, cars or joggers", "Several of these"]),
         ("At what distance can your dog notice a trigger and still eat a treat?",
          ["Same side of the street", "Across the street", "Half a block away", "Not sure yet"]),
         ("What does the reaction look like?",
          ["Staring and stiffening", "Barking", "Barking and lunging", "Trying to flee"])],
        "Distance is your safety tool: train where your dog can notice the trigger and still think, and "
        "leave or cross the street the moment they cannot take food. Use a well-fitted harness and a "
        "secure leash near roads, and consider muzzle training (taught kindly, with treats) if there is "
        "any bite risk. Never punish reactivity or force greetings to 'socialise' your dog. If there has "
        "been a bite, or you cannot hold your dog safely, work with a qualified behaviourist in person."),
    "Leash Reactivity: Emergency Moves": (
        [("How much warning do you get before your dog reacts?",
          ["Plenty — I see it building", "A few seconds", "None — it explodes"]),
         ("Which situations are hardest?",
          ["Narrow pavements / head-on dogs", "Dogs behind fences", "Busy parks and cafes", "Everywhere"]),
         ("Does your dog take treats outdoors when calm?",
          ["Yes, happily", "Only high-value treats", "No"])],
        "These moves are for getting out of trouble, not for training through it: turn, arc or step aside "
        "early, before your dog is over threshold. Keep the leash secure, watch for traffic when you "
        "U-turn, and do not let strangers or their dogs rush in to say hello. If your dog has bitten or "
        "you are being pulled over, use a harness with a front clip, consider a kindly taught muzzle, and "
        "get hands-on help from a qualified behaviourist."),
    "No More Pulling: Take it Outdoors": (
        [("Where does pulling start?",
          ["At the front door", "As soon as we reach the street", "Only near parks or other dogs", "The whole walk"]),
         ("What gear do you walk in?",
          ["Collar", "Back-clip harness", "Front-clip harness", "Head collar"]),
         ("How long can your dog walk on a loose leash today?",
          ["A few steps", "A minute or two", "Most of a quiet street"])],
        "Use a well-fitted harness rather than a collar for a strong puller, and never use leash jerks, "
        "choke chains or prong collars — they can injure the neck and make walks more stressful. Practise "
        "first in quiet places, keep sessions short, and let sniffing be part of the reward. If pulling "
        "comes with coughing, gagging, limping or a sudden change in walking, see your vet before training "
        "through it."),
    "No More Pulling: Start at Home": (
        [("How does your dog react when the leash comes out?",
          ["Calm", "Excited but manageable", "Wild — jumping and spinning"]),
         ("Can your dog walk beside you indoors for a treat?",
          ["Yes", "A few steps", "Not yet"]),
         ("What rewards work best at home?",
          ["Food treats", "Toys or play", "Praise and fuss"])],
        "Indoor practice should stay boring and kind: no leash corrections, no dragging your dog into "
        "position, and stop while it is still going well. Check harness fit — rubbing, chafing or a dog "
        "freezing when gear goes on means the equipment or the pace is wrong. Build the outdoor step "
        "gradually; a dog who is perfect in the hallway still needs quiet streets before busy ones."),
    "From Anxiety to Calm Home Alone": (
        [("How long can your dog stay calm alone right now?",
          ["Under a minute", "A few minutes", "10–30 minutes", "Longer, but not reliably"]),
         ("What tells you they're stressed?",
          ["Pacing, panting or drooling", "Barking or howling", "Damage near doors", "Toilet accidents"]),
         ("Can you avoid leaving them longer than they can cope with while training?",
          ["Yes", "Mostly", "It's difficult"])],
        "Build alone time in tiny, successful steps and never jump from minutes to hours — one panic "
        "episode can undo weeks of work. While training, arrange cover for real absences instead of "
        "leaving your dog to panic, and never punish anything you find when you return. Film short "
        "absences if you can; drooling, vomiting, self-injury or escape attempts mean you should involve "
        "your vet and a qualified behaviourist, as medication is sometimes needed alongside training."),
    "Accident-Free Puppy": (
        [("How old is your puppy?",
          ["Under 3 months", "3–4 months", "4–6 months", "Over 6 months"]),
         ("When do accidents happen most?",
          ["After sleep, food or play", "Overnight", "When I miss the signs", "Seems random"]),
         ("How often are toilet breaks happening?",
          ["Every hour or so", "Every 2–3 hours", "Only a few times a day"])],
        "Never punish accidents, rub your puppy's nose in them, or scold after the fact — puppies cannot "
        "connect it, and it teaches them to hide to toilet. Clean with an enzyme cleaner so the spot does "
        "not smell like a toilet, and reward outdoor success on the spot. See your vet if accidents come "
        "with straining, blood in urine, diarrhoea, much more drinking, or a sudden regression in a "
        "previously clean puppy; unvaccinated puppies should toilet on pads or grass patches away from "
        "communal dog areas."),
    "Stop the Reactive Cycle": (
        [("What are your dog's main triggers?",
          ["Other dogs", "People", "Vehicles or bikes", "Sounds"]),
         ("How close can a trigger get before your dog reacts?",
          ["Very close is fine", "Across the street", "Far away still sets them off"]),
         ("How quickly does your dog recover after reacting?",
          ["Seconds", "A few minutes", "Stays wound up for the rest of the walk"])],
        "Train below threshold: if your dog is barking and lunging, their thinking brain is offline and "
        "no learning is happening — create distance calmly instead of correcting them. Protect rest days "
        "too, as stress stacks across the week. Never use punishment-based tools for reactivity. If there "
        "is snapping or biting, or walks feel unsafe, get a qualified behaviourist and a vet check for "
        "pain, which quietly lowers many dogs' thresholds."),
    "Why Reactivity Training Fails": (
        [("Where do you usually practise?",
          ["Quiet places, far from triggers", "On normal walks", "Wherever triggers appear"]),
         ("How often do walks end in a big reaction?",
          ["Rarely", "A few times a week", "Most walks"]),
         ("Does your dog get rest days and sniffy, low-pressure walks?",
          ["Yes", "Sometimes", "Not really"])],
        "Most 'failed' reactivity training is really training that is too hard, too close or too often: "
        "make it easier before you make it longer, and end sessions while your dog is still calm and "
        "taking treats. Never punish a reaction or flood your dog with triggers to 'get them used to it'. "
        "If progress has stalled for weeks, or there is any bite history, a qualified behaviourist and a "
        "vet pain check will help more than repeating the same walks harder."),
    "Common Feeding Mistakes": (
        [("How do you decide portion size?",
          ["Weigh it / follow the guide", "By eye", "Bowl kept topped up"]),
         ("How much of the day is treats and extras?",
          ["Very little", "A fair amount", "Probably too much"]),
         ("Any vomiting, loose stools or itching recently?",
          ["No", "Occasionally", "Often"])],
        "Never feed chocolate, grapes, raisins, onions, garlic, macadamia nuts, caffeine, alcohol or "
        "anything with xylitol (check peanut butter labels) — these can be fatal, and suspected poisoning "
        "means a vet call immediately, not waiting for symptoms. Change foods gradually over about a "
        "week, and check body condition with your vet rather than guessing portions, especially for "
        "puppies, seniors and dogs gaining or losing weight without explanation."),
    "Smart Feeding for Dogs": (
        [("What life stage is your dog?",
          ["Puppy", "Adult", "Senior"]),
         ("How is their body condition?",
          ["Lean — ribs easy to feel", "About right", "Carrying extra weight", "Too thin"]),
         ("Any itchy skin, ear problems, paw licking or loose stools?",
          ["None", "One of these", "Several"])],
        "Feed a complete diet matched to life stage, and do not stack supplements on top of a complete "
        "food without vet advice — extra nutrients can overload organs, especially in puppies. Homemade "
        "or raw diets need proper formulation and hygiene; an unbalanced recipe fed for months can do "
        "real harm. Persistent itching, ear infections, vomiting, loose stools or weight change are vet "
        "conversations, not label-reading problems."),
    "Your Puppy Treat Guide": (
        [("How old is your puppy?",
          ["Under 3 months", "3–6 months", "Over 6 months"]),
         ("What treats do you use most?",
          ["Part of daily kibble", "Soft training treats", "Chews and extras", "Human food scraps"]),
         ("Any loose stools since starting treats?",
          ["No", "Sometimes", "Yes"])],
        "Keep treats under about 10% of daily calories and use part of the daily kibble for training so "
        "growth stays on track. Never give chocolate, grapes, raisins, onions, garlic, macadamia nuts or "
        "xylitol-sweetened foods, and avoid cooked bones and hard chews that can crack puppy teeth. "
        "Introduce new treats one at a time; vomiting, diarrhoea or itching after a new treat means stop "
        "it and talk to your vet if it continues."),
    "Stop Food-Stealing": (
        [("Where does the stealing happen?",
          ["Counters and tables", "Bins", "On walks / from the ground", "From people's hands or plates"]),
         ("What does your dog do if you approach stolen food?",
          ["Drops it happily", "Runs off with it", "Freezes or growls", "Has snapped"]),
         ("Can you manage access with gates, lids and clear counters?",
          ["Yes", "Partly", "Not really"])],
        "Management comes first: clear counters, lidded bins and gates prevent rehearsals and poisonings. "
        "Never chase, corner or pry food from your dog's mouth — trade for something better, and if your "
        "dog freezes, growls or snaps over food, stop and get a qualified behaviourist, as resource "
        "guarding needs its own careful plan. Know the toxic list (chocolate, grapes, xylitol, onions) "
        "and call your vet immediately if anything risky is eaten."),
}

# Empty protocol tasks in the source data, filled from the linked lesson.
EMPTY_TASK_FILLS = {
    ("Fix Reactive Barking", 3):
        "Keep sessions short and successful: reward calm looking at triggers from a safe distance, "
        "end before your dog gets overwhelmed, and note the distance that worked so tomorrow starts there.",
    ("Bye-Bye, Attention Barking", 2):
        "When barking starts, go still and boring — no eye contact, talking or touching — and the moment "
        "your dog is quiet, calmly reward that quiet with attention or a treat. Expect a louder burst "
        "before it gets better; giving in during the burst teaches longer barking.",
    ("Bye-Bye, Attention Barking", 3):
        "Pay for quiet before your dog has to ask: reward settled behaviour through the day, keep "
        "exercise, sniffing, play and sleep topped up, and make sure everyone at home follows the same rule.",
    ("Accident-Free Puppy", 1):
        "Accidents are information, not naughtiness. If you catch your puppy mid-accident, calmly take "
        "them to the toilet spot and reward finishing there; if you find it later, just clean with an "
        "enzyme cleaner and shorten the gap before the next break.",
    ("Accident-Free Puppy", 4):
        "Pad shredding usually means boredom or teething. Give legal chews and play before pen time, "
        "keep pads in a holder or switch to a grass patch, and reward calm behaviour in the pen so it "
        "stays a rest space, not a toy box.",
}

NEW_SOLVERS = [
    {
        "id": "solver-biting",
        "title": "Stop Biting & Mouthing",
        "premium": False,
        "assessment": [
            {"q": "What does the biting look like?",
             "options": ["Playful mouthing, relaxed body", "Hard nips during play or excitement",
                         "Stiff body, growling or guarding", "Snapping when handled or approached"]},
            {"q": "Has a bite broken skin?",
             "options": ["Never", "Once, during play", "Yes — more than once"]},
            {"q": "When does it happen most?",
             "options": ["During play", "When overtired or overexcited",
                         "Around food, toys or resting spots", "When touched, groomed or picked up"]},
        ],
        "protocol": [
            {"day": 1, "title": "Mouthing vs. aggressive bites",
             "task": "Learn the difference first: mouthing is gentle, playful and loose-bodied; aggressive "
                     "bites are harder or sudden, with a stiff body, growling, guarding or fear. Which one "
                     "you have decides everything that follows.",
             "lessonId": "wz-lesson-5a955b47-c26c-4daa-b513-cb5ca1a7d2f7"},
            {"day": 2, "title": "Don't Bite (GoDog)",
             "task": "Never use your hands as toys. Play with a toy instead, praise biting the toy, and when "
                     "teeth meet skin, say 'No' calmly and pause until your dog settles.",
             "lessonId": "gd-lesson-lesson_dont_bite"},
            {"day": 3, "title": "Help your dog quit mouthing",
             "task": "The moment mouthing starts, stop moving — quick reactions look like a game. Redirect "
                     "to a chew or a simple cue like Sit, then praise the right choice like you mean it.",
             "lessonId": "wz-lesson-eb92da66-a7a8-43a0-a4c3-122be0d68e3a"},
            {"day": 4, "title": "Stop mouthing with time-outs",
             "task": "If redirection is not working, calmly end the fun: leave the room or guide your dog "
                     "behind a gate for 2–3 minutes. Return calmly, offer a toy, and repeat the same rule "
                     "every time — consistency is the training.",
             "lessonId": "wz-lesson-12749785-4a99-430e-b2ae-64e7092e9c3e"},
            {"day": 5, "title": "Bite inhibition training",
             "task": "Teach a soft mouth: light mouthing keeps the game going, hard bites get an 'Ouch', "
                     "crossed arms and a brief pause in attention. Start young if you can, and keep "
                     "sessions short and cheerful.",
             "lessonId": "wz-lesson-2d44593e-4a06-4651-9f3f-28169d8ac93e"},
        ],
        "safety": "Never punish biting — no hitting, scruffing, holding the muzzle shut or pinning your "
                  "dog down; it makes hands scary and bites more likely, not less. Supervise children with "
                  "dogs at all times and separate them with gates when you cannot watch. See your vet if "
                  "biting starts suddenly or when touched (pain is a common cause), and get a qualified "
                  "behaviourist — not just this protocol — if bites break skin, or come with stiffness, "
                  "growling, guarding food/toys/spaces, or fear. Wash any bite wound well and seek medical "
                  "advice for punctures, swelling or bites to hands and faces.",
    },
    {
        "id": "solver-toilet",
        "title": "Toilet Training, Sorted",
        "premium": False,
        "assessment": [
            {"q": "How old is your dog?",
             "options": ["Under 3 months", "3–6 months", "6–12 months", "Adult / rescue"]},
            {"q": "Where do accidents happen?",
             "options": ["Anywhere indoors", "Near the door", "On pads, but also off them", "Mostly overnight"]},
            {"q": "How often do toilet breaks happen now?",
             "options": ["Every hour or so", "Every 2–3 hours", "A few times a day", "Only when they ask"]},
            {"q": "Any straining, blood, diarrhoea or much more drinking than usual?",
             "options": ["No", "Yes — one of these", "Not sure"]},
        ],
        "protocol": [
            {"day": 1, "title": "Potty training basics",
             "task": "Set up the kit — crate or playpen, pads or grass patch, leash, treats, enzyme cleaner — "
                     "and a schedule: roughly one hour of holding time per month of age, starting with "
                     "hourly breaks.",
             "lessonId": "wz-lesson-f71e009b-073c-4443-9469-42a64183bfc0"},
            {"day": 2, "title": "Accident-proof your pup",
             "task": "Prevention beats correction: supervise or use a crate between breaks, interrupt "
                     "accidents calmly and guide to the right spot, and clean misses with enzyme cleaner "
                     "without scolding.",
             "lessonId": "wz-lesson-58358af8-809f-4dae-84ef-6f49332226a9"},
            {"day": 3, "title": "Toilet (GoDog)",
             "task": "Shrink the world first: sleep box beside a pad, praise every success on the pad, then "
                     "move the pad step by step toward the door and finally outside with you.",
             "lessonId": "gd-lesson-lesson_toilet_advanced"},
            {"day": 4, "title": "Fix potty mistakes",
             "task": "Same spot, same cue ('Go potty'), breaks after meals, naps, play and before bed. Learn "
                     "the signs — sniffing, circling, whining, pacing — and reward success on the spot.",
             "lessonId": "wz-lesson-69b7a5b8-2046-40fe-9727-cfadbbedc57f"},
            {"day": 5, "title": "Nighttime accidents",
             "task": "Puppies under six months cannot hold it all night: last trip out before bed, water "
                     "limited about an hour before, and a boring, business-only night break with no play.",
             "lessonId": "wz-lesson-9052ab13-a575-42e9-b1c4-f821686c3449"},
        ],
        "safety": "Never punish accidents or rub your dog's nose in them — it teaches hiding, not toilet "
                  "training. Clean with an enzyme cleaner and reward the right place immediately. See your "
                  "vet promptly if there is straining, blood in urine or stool, diarrhoea, vomiting, much "
                  "more drinking and urinating, or a sudden regression in a previously clean dog; those are "
                  "medical signs, not training problems. Unvaccinated puppies should use pads or a grass "
                  "patch at home and avoid communal dog toilet areas until your vet says otherwise.",
    },
    {
        "id": "solver-jumping",
        "title": "Stop Jumping Up",
        "premium": False,
        "assessment": [
            {"q": "Who gets jumped on?",
             "options": ["Me, at greetings", "Guests at the door", "People on walks", "Everyone"]},
            {"q": "What usually happens right after a jump?",
             "options": ["Attention, touch or talking", "Being pushed off", "Laughter / excitement", "I turn away and ignore"]},
            {"q": "Can your dog sit on cue when calm?",
             "options": ["Yes, reliably", "Sometimes", "Not yet"]},
            {"q": "Is anyone at risk — small children, elderly visitors, a big strong dog?",
             "options": ["Yes", "No", "Sometimes"]},
        ],
        "protocol": [
            {"day": 1, "title": "The reasons behind jumping",
             "task": "Jumping is a greeting aimed at your face, and almost any reaction — attention, touch, "
                     "eye contact — accidentally rewards it. Spot what your dog is earning from each jump.",
             "lessonId": "wz-lesson-8a1a7d72-d96a-4444-871b-6b288f7193b2"},
            {"day": 2, "title": "Puppy jumping must-knows",
             "task": "Prevent rehearsals with gates or a crate at greetings, ignore jumping completely, and "
                     "reward four paws on the floor. One rule for everyone in the house, every time.",
             "lessonId": "wz-lesson-f153ff2f-78d1-4835-9384-7b093016f661"},
            {"day": 3, "title": "Don't jump (GoDog)",
             "task": "Practise reunions on purpose: after a separation, stay calm, ask for Sit if your dog "
                     "knows it, and praise the moment jumping stops — calm greetings are what earn fuss.",
             "lessonId": "gd-lesson-lesson_dont_jump"},
            {"day": 4, "title": "How to fix jumping: sit to greet",
             "task": "Teach the replacement behaviour: on leash, the entering person asks for Sit before any "
                     "jumping, then kneels to pet. Start with the person who excites your dog least and "
                     "build up person by person.",
             "lessonId": "wz-lesson-31e5a5ea-19f5-40d0-86ad-12b110fc802c"},
        ],
        "safety": "Never knee your dog in the chest, step on paws, push them off roughly or use punishment "
                  "collars — it hurts, frightens, and often makes greeting behaviour worse. Manage risk "
                  "while training: leash or gate your dog for guests, especially children and elderly "
                  "visitors, and brief visitors to ignore jumping and reward calm. If jumping comes with "
                  "growling, snapping, guarding the door, or your dog cannot settle at all, see your vet "
                  "and a qualified behaviourist rather than practising with real guests.",
    },
]


def main() -> int:
    pack = json.loads(PACK.read_text(encoding="utf-8"))
    lessons = {l["id"]: l for l in pack["lessons"]}
    programmes = {p["id"]: p for p in pack["programmes"]}

    # 1. meta + title + reminder seed
    pack["meta"]["note"] = pack["meta"]["note"].replace(
        "230 breeds enriched", "229 breeds enriched")
    for prog in pack["programmes"]:
        if prog["title"] == "Puppy Course Course":
            prog["title"] = "Puppy Course"
    for seed in pack["remindersSeed"]:
        seed["title"] = seed["title"].replace(
            "Brush Milo's coat + check ears", "Brush your dog's coat + check ears")

    # 2. existing solvers: copy + lesson refs + empty-task fills
    seen_titles = set()
    for solver in pack["solvers"]:
        if solver["id"] in {s["id"] for s in NEW_SOLVERS}:
            continue
        title = " ".join(solver["title"].split())
        solver["title"] = title.replace("Anxiеty", "Anxiety")  # Cyrillic е in source
        key = solver["title"]
        if key not in COPY:
            print(f"NO COPY for solver {solver['id']} title={key!r}", file=sys.stderr)
            return 1
        seen_titles.add(key)
        assessment, safety = COPY[key]
        solver["assessment"] = [{"q": q, "options": opts} for q, opts in assessment]
        solver["safety"] = safety
        # protocol order matches the source Woofz programme's lessonIds 1:1
        source = programmes.get("wz-prog-" + solver["id"].removeprefix("wz-solver-"))
        if source and len(source["lessonIds"]) == len(solver["protocol"]):
            for day, lesson_id in zip(solver["protocol"], source["lessonIds"]):
                day["lessonId"] = lesson_id
        for day in solver["protocol"]:
            if not day["task"].strip():
                fill = EMPTY_TASK_FILLS.get((key, day["day"]))
                if fill:
                    day["task"] = fill

    missing = set(COPY) - seen_titles
    if missing:
        print(f"COPY titles not found in pack: {missing}", file=sys.stderr)
        return 1

    # 3. new solvers (replace if re-run)
    pack["solvers"] = [s for s in pack["solvers"]
                       if s["id"] not in {n["id"] for n in NEW_SOLVERS}] + NEW_SOLVERS

    # verify before writing
    assert len(pack["solvers"]) == 23, len(pack["solvers"])
    for solver in pack["solvers"]:
        assert "PLACEHOLDER" not in json.dumps(solver), solver["id"]
        assert solver["assessment"] and solver["safety"].strip(), solver["id"]
        for day in solver["protocol"]:
            assert day.get("lessonId") in lessons, (solver["id"], day)
            assert day["task"].strip(), (solver["id"], day["day"])
    enriched = sum(1 for b in pack["breeds"] if "Scores:" in b.get("care", ""))
    assert enriched == 229, enriched
    assert "229 breeds enriched" in pack["meta"]["note"]
    assert not any(p["title"] == "Puppy Course Course" for p in pack["programmes"])
    assert not any("Milo" in r["title"] for r in pack["remindersSeed"])

    PACK.write_text(json.dumps(pack, ensure_ascii=False, separators=(",", ":")),
                    encoding="utf-8")
    print(f"OK solvers={len(pack['solvers'])} enriched_breeds={enriched} "
          f"programmes={len(pack['programmes'])} lessons={len(pack['lessons'])}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
